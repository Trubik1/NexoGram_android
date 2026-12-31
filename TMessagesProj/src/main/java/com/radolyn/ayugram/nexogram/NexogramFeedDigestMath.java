package com.radolyn.ayugram.nexogram;

import java.util.*;
import java.util.regex.*;

public final class NexogramFeedDigestMath {
    private static final Pattern URL = Pattern.compile("(?i)(?:https?://|www\\.|t\\.me/|telegram\\.me/)\\S+");
    private static final Pattern AD = Pattern.compile("(?:^|[^\\p{L}\\d])(?:erid\\b|реклама\\b|промо[ -]?код[а-я]*\\b|#ad\\b)");
    private static final Pattern REF = Pattern.compile("(?i)[?&](?:ref|referral|ref_src|start(?:app|attach|group|channel)?)=[^&#\\s]+");
    private static final Pattern WORD = Pattern.compile("[\\p{L}\\p{N}]+");
    static final double THRESHOLD = .72;

    private NexogramFeedDigestMath() {}

    static boolean advertising(String text) {
        if (AD.matcher(text.toLowerCase(Locale.ROOT)).find()) return true;
        Matcher links = URL.matcher(text);
        while (links.find()) {
            String url = links.group();
            if (!url.contains("://")) url = "https://" + url;
            if (REF.matcher(url).find() && !url.equals(NexogramUrlCleaner.clean(url))) return true;
        }
        return false;
    }

    static String normalize(String text) {
        Matcher words = WORD.matcher(URL.matcher(text.toLowerCase(Locale.ROOT)).replaceAll(" ").replace('ё','е'));
        StringBuilder out = new StringBuilder();
        while (words.find()) {
            if (out.length() != 0) out.append(' ');
            out.append(words.group());
        }
        return out.toString();
    }

    static Set<String> shingles(String key) {
        String[] words = key.split(" ");
        Set<String> set = new HashSet<>();
        if (words.length >= 5) {
            for (int i = 1; i < words.length; i++) set.add(words[i-1] + " " + words[i]);
        }
        return set;
    }

    static double similarity(Set<String> a, Set<String> b) {
        int overlap = 0;
        for (String pair : a) if (b.contains(pair)) overlap++;
        return overlap == 0 ? 0 : (double) overlap / (a.size() + b.size() - overlap);
    }

    public static final class Post {
        final long channel;
        final int id, date;
        final String source, text, origin, links;

        Post(long channel, int id, int date, String source, String text, String origin, String links) {
            this.channel = channel;
            this.id = id;
            this.date = date;
            this.source = source;
            this.text = text;
            this.origin = origin;
            this.links = links;
        }
    }

    public static final class Card {
        final Post first;
        final Map<Long, Post> sources = new LinkedHashMap<>();
        final Set<String> pairs;
        Card(Post post, Set<String> pairs) {
            first = post;
            this.pairs = pairs;
        }
    }

    public static List<Card> group(List<Post> posts, long since, boolean hideAds) {
        List<Post> ordered = new ArrayList<>();
        for (Post post : posts) {
            if (post.date >= since && !(hideAds && advertising(post.text + " " + post.links))) ordered.add(post);
        }
        ordered.sort(Comparator.comparingInt((Post p) -> p.date).reversed()
                .thenComparingLong(p -> p.channel).thenComparingInt(p -> -p.id));
        Map<String, Card> exact = new HashMap<>(), originals = new HashMap<>();
        Map<String, List<Card>> index = new HashMap<>();
        List<Card> result = new ArrayList<>();
        for (Post post : ordered) {
            String key = normalize(post.text);
            Card match = originals.get(post.origin);
            if (match == null) match = exact.get(key);
            if (match == null) {
                Set<String> pairs = shingles(key);
                // Only compare stories with a shared word pair. Keep the newest as representative.
                Set<Card> candidates = new LinkedHashSet<>();
                for (String pair : pairs) {
                    List<Card> hits = index.get(pair);
                    if (hits != null) candidates.addAll(hits);
                }
                double best = 0;
                for (Card candidate : candidates) {
                    double score = similarity(pairs, candidate.pairs);
                    if (score >= THRESHOLD && score > best) {
                        best = score;
                        match = candidate;
                    }
                }
                if (match == null) {
                    match = new Card(post, pairs);
                    result.add(match);
                    for (String pair : pairs) index.computeIfAbsent(pair, k -> new ArrayList<>()).add(match);
                }
            }
            if (!key.isEmpty()) exact.put(key, match);
            if (post.origin != null) originals.put(post.origin, match);
            match.sources.putIfAbsent(post.channel, post);
        }
        return result;
    }

    static List<Card> search(List<Card> cards, String query) {
        String needle = query.trim().toLowerCase(Locale.ROOT);
        if (needle.isEmpty()) return cards;
        List<Card> filtered = new ArrayList<>();
        for (Card card : cards) {
            for (Post post : card.sources.values()) {
                if ((post.source + " " + post.text).toLowerCase(Locale.ROOT).contains(needle)) {
                    filtered.add(card);
                    break;
                }
            }
        }
        return filtered;
    }
}
