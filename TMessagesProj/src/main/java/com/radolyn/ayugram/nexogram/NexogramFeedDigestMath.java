package com.radolyn.ayugram.nexogram;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Pure cache snapshot -> stories -> filtered reading list. No UI or network work. */
public final class NexogramFeedDigestMath {
    private static final Pattern URL = Pattern.compile("(?i)(?:https?://|www\\.|t\\.me/|telegram\\.me/)\\S+");
    private static final Pattern AD = Pattern.compile(
            "(?<![\\p{L}\\p{N}])(?:erid(?![\\p{L}\\p{N}])|промо[ -]?код[а-я]*(?![\\p{L}\\p{N}])|#(?:ad|реклама)(?![\\p{L}\\p{N}]))"
            + "|(?:^|[\\n\\r.!?·|\\[(])\\h*реклама(?=$|[\\n\\r.:,;|)\\]])"
            + "|(?<![\\p{L}\\p{N}])реклама[.!]?\\s*$");
    private static final Pattern REF = Pattern.compile("(?i)[?&](?:ref|referral|ref_src|ref_url|start(?:app|attach|group|channel)?)=[^&#\\s]+");
    private static final Pattern WORD = Pattern.compile("[\\p{L}\\p{N}]+");
    // A changed date, price or negation can reverse the meaning of an otherwise identical dispatch.
    private static final Pattern FACT = Pattern.compile("[+\\-−]?\\p{N}+(?:[.,:]\\p{N}+)*%?|(?<![\\p{L}\\p{N}])(?:не|нет|без|нельзя|not|no)(?![\\p{L}\\p{N}])");
    static final double THRESHOLD = .72;
    private static final Comparator<Post> NEWEST = Comparator.comparingInt((Post p) -> p.date).reversed()
            .thenComparingLong(p -> p.channel).thenComparingInt(p -> -p.id);

    private NexogramFeedDigestMath() {}

    static boolean advertising(String text) {
        if (AD.matcher(fold(text)).find()) return true;
        Matcher links = URL.matcher(text);
        while (links.find()) {
            String url = links.group();
            if (!url.contains("://")) url = "https://" + url;
            // A plain ?start= timestamp on a video is not a Telegram referral.
            if (REF.matcher(url).find() && !REF.matcher(NexogramUrlCleaner.clean(url)).find()) return true;
        }
        return false;
    }

    static String fold(String text) {
        return text.toLowerCase(Locale.ROOT).replace('ё', 'е');
    }

    private static String normalizedWords(String text) {
        Matcher words = WORD.matcher(text);
        StringBuilder out = new StringBuilder(text.length());
        while (words.find()) {
            if (out.length() != 0) out.append(' ');
            out.append(text, words.start(), words.end());
        }
        return out.toString();
    }

    private static String facts(String text) {
        Matcher values = FACT.matcher(text);
        StringBuilder out = new StringBuilder();
        while (values.find()) out.append(text, values.start(), values.end()).append(' ');
        return out.toString();
    }

    // Sorted primitive bigram fingerprints keep the index bounded for long Telegram captions.
    static long[] shingles(String key) {
        int count = 0;
        for (int i = 0; i < key.length(); i++) if (key.charAt(i) == ' ') count++;
        if (count < 4) return new long[0];
        long[] pairs = new long[count];
        int previous = 0, current = key.indexOf(' ') + 1;
        for (int i = 0; i < count; i++) {
            int end = key.indexOf(' ', current);
            if (end < 0) end = key.length();
            long hash = 1;
            for (int j = previous; j < end; j++) hash = 1_000_003L * hash + key.charAt(j);
            pairs[i] = hash;
            previous = current;
            current = end + 1;
        }
        Arrays.sort(pairs);
        int size = 1;
        for (int i = 1; i < pairs.length; i++) {
            if (pairs[i] != pairs[size - 1]) pairs[size++] = pairs[i];
        }
        return size == count ? pairs : Arrays.copyOf(pairs, size);
    }

    static double similarity(long[] a, long[] b) {
        int i = 0, j = 0, intersection = 0;
        while (i < a.length && j < b.length) {
            if (a[i] == b[j]) {
                intersection++;
                i++;
                j++;
            } else if (a[i] < b[j]) i++;
            else j++;
        }
        return intersection == 0 ? 0 : (double) intersection / (a.length + b.length - intersection);
    }

    public static final class Post {
        final long channel;
        final int id, date;
        final String source, text, origin, links;
        final boolean restricted;
        private String foldedText;

        Post(long channel, int id, int date, String source, String text, String origin, String links) {
            this(channel, id, date, source, text, origin, links, false);
        }

        Post(long channel, int id, int date, String source, String text, String origin, String links, boolean restricted) {
            this.channel = channel;
            this.id = id;
            this.date = date;
            this.source = source == null ? "Канал" : source;
            this.text = text;
            this.origin = origin;
            this.links = links;
            this.restricted = restricted;
        }

        // Lazily populated on the feed worker, never on Telegram's storage queue.
        String folded() {
            if (foldedText == null) foldedText = fold(text);
            return foldedText;
        }
    }

    public static final class Card {
        final Post first;
        final Map<Long, Post> sources;
        final List<Post> posts;

        Card(Post post) {
            first = post;
            sources = new LinkedHashMap<>();
            posts = new ArrayList<>();
        }

        private Card(Card original, Post match) {
            first = match;
            posts = original.posts;
            sources = new LinkedHashMap<>(original.sources);
            sources.put(match.channel, match);
        }

        Card matching(long channel, String needle) {
            for (Post post : posts) {
                if (channel != 0 && channel != post.channel) continue;
                if (needle.isEmpty() || fold(post.source).contains(needle) || post.folded().contains(needle)) {
                    return first == post ? this : new Card(this, post);
                }
            }
            return null;
        }
    }

    static final class Digest {
        final List<Card> cards = new ArrayList<>();
        int hiddenAds;
        int duplicates;
    }

    // Prefix filter: Jaccard >= t requires at least ceil(t*n) common pairs in a set
    // of size n. Its first common pair must therefore be in BOTH sorted prefixes.
    private static int prefixLength(int n) {
        return n == 0 ? 0 : n - (int) Math.ceil(n * THRESHOLD) + 1;
    }

    private static final class Story {
        final long[] pairs;
        final long[] bins = new long[8];
        final String facts;
        final Card card;
        int lastSeen;

        Story(long[] pairs, String facts, Card card) {
            this.pairs = pairs;
            this.facts = facts;
            this.card = card;
            for (long pair : pairs) {
                int bin = Long.hashCode(pair) & 511;
                bins[bin >>> 6] |= 1L << (bin & 63);
            }
        }

        // Every occupied bin missing from the other story proves at least one
        // missing pair. Collisions only weaken this bound; they never reject a hit.
        boolean possible(Story other) {
            if (!facts.equals(other.facts)) return false;
            int a = pairs.length, b = other.pairs.length;
            double required = Math.max(a, b) * THRESHOLD;
            if (Math.min(a, b) < required) return false;
            int possible = a;
            for (int i = 0; i < bins.length; i++) {
                possible -= Long.bitCount(bins[i] & ~other.bins[i]);
                if (possible < required) return false;
            }
            return true;
        }
    }

    private static final class Index {
        final Map<Long, ArrayList<Story>> prefixes = new HashMap<>();
        int sequence;

        Card findOrCreate(Post post, String key, String facts) {
            long[] pairs = shingles(key);
            int length = prefixLength(pairs.length);
            Story candidate = new Story(pairs, facts, new Card(post));
            double best = 0;
            Card match = null;
            sequence++;
            for (int i = 0; i < length; i++) {
                List<Story> hits = prefixes.get(pairs[i]);
                if (hits == null) continue;
                for (Story story : hits) {
                    if (story.lastSeen == sequence) continue;
                    story.lastSeen = sequence;
                    if (!candidate.possible(story)) continue;
                    double score = similarity(pairs, story.pairs);
                    if (score >= THRESHOLD && score > best) {
                        best = score;
                        match = story.card;
                    }
                }
            }
            if (match != null) return match;
            for (int i = 0; i < length; i++) {
                prefixes.computeIfAbsent(pairs[i], k -> new ArrayList<>(1)).add(candidate);
            }
            return candidate.card;
        }
    }

    public static List<Card> group(List<Post> posts, long since, boolean hideAds) {
        return digest(posts, since, hideAds).cards;
    }

    static Digest digest(List<Post> posts, long since, boolean hideAds) {
        Digest result = new Digest();
        List<Post> ordered = new ArrayList<>();
        for (Post post : posts) {
            if (post.date < since) continue;
            if (hideAds && advertising(post.text + " " + post.links)) result.hiddenAds++;
            else ordered.add(post);
        }
        ordered.sort(NEWEST);
        Map<String, Card> exact = new HashMap<>(), originals = new HashMap<>();
        Index index = new Index();
        for (Post post : ordered) {
            String clean = URL.matcher(post.folded()).replaceAll(" ");
            String key = normalizedWords(clean);
            String facts = facts(clean);
            String identity = key.isEmpty() ? null : facts + '\n' + key;
            Card match = originals.get(post.origin);
            if (match == null && identity != null) match = exact.get(identity);
            if (match == null) match = index.findOrCreate(post, key, facts);
            if (match.posts.isEmpty()) result.cards.add(match);
            else result.duplicates++;
            if (identity != null) exact.put(identity, match);
            if (post.origin != null) originals.put(post.origin, match);
            match.sources.putIfAbsent(post.channel, post);
            match.posts.add(post);
        }
        return result;
    }

    static List<Card> search(List<Card> cards, String query) {
        return search(cards, query, 0);
    }

    static List<Card> search(List<Card> cards, String query, long channel) {
        String needle = fold(query.trim());
        if (needle.isEmpty() && channel == 0) return cards;
        List<Card> filtered = new ArrayList<>();
        for (Card card : cards) {
            Card match = card.matching(channel, needle);
            if (match != null) filtered.add(match);
        }
        filtered.sort((a,b) -> NEWEST.compare(a.first, b.first));
        return filtered;
    }

    static boolean singular(int count) {
        return count % 10 == 1 && count % 100 != 11;
    }

    private static String countLabel(int n, String one, String few, String many) {
        if (singular(n)) return n + " " + one;
        boolean plural = n % 10 >= 2 && n % 10 <= 4 && (n % 100 < 12 || n % 100 > 14);
        return n + " " + (plural ? few : many);
    }

    static String statistics(Digest result, boolean atLimit) {
        String summary = result.cards.isEmpty() ? "Нет новостей" :
                countLabel(result.cards.size(), "новость", "новости", "новостей");
        if (result.duplicates > 0) summary += " · " + countLabel(result.duplicates, "повтор", "повтора", "повторов");
        if (result.hiddenAds > 0) summary += " · Скрыто по фильтру " + result.hiddenAds;
        return summary + (atLimit ? " · Кэш до 2 000 записей" : " · Из кэша");
    }

    // Keep a hit deep in a long post visible within the collapsed card.
    static String excerpt(String text, String needle) {
        int start = 0;
        if (!needle.isEmpty()) {
            String folded = fold(text);
            int hit = folded.length() == text.length() ? folded.indexOf(needle) : -1;
            if (hit > 0 && hit <= text.length()) {
                start = Math.max(hit - 48, text.lastIndexOf('\n', hit - 1) + 1);
                if (start < text.length() && Character.isLowSurrogate(text.charAt(start))) start++;
            }
        }
        int end = Math.min(text.length(), start + 640);
        if (end < text.length() && Character.isHighSurrogate(text.charAt(end - 1))) end--;
        return (start > 0 ? "…" : "") + text.substring(start, end) + (end < text.length() ? "…" : "");
    }

    static List<Post> forSummary(List<Card> visible) {
        List<Post> selected = new ArrayList<>();
        for (Card card : visible) {
            if (card.first.restricted) continue;
            selected.add(card.first);
            if (selected.size() == 30) break;
        }
        return selected;
    }

    static String prompt(List<Post> selected) {
        StringBuilder prompt = new StringBuilder();
        for (Post post : selected) {
            if (post.restricted) continue;
            int end = Math.min(600, post.text.length());
            if (end > 0 && Character.isHighSurrogate(post.text.charAt(end - 1))) end--;
            prompt.append(post.source).append(" — ").append(post.text, 0, end).append("\n\n");
        }
        return prompt.toString();
    }
}
