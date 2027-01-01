package com.radolyn.ayugram.nexogram;

import java.util.HashSet;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Only the slug or a collection name is passed to Telegram. Never fetch a pasted URL. */
public final class NexogramQrGiftQuery {
    private static final Pattern NFT = Pattern.compile(
            "(?i)^(?:(?:https?://)?(?:www\\.)?(?:t\\.me|telegram\\.me)/nft/|tg://nft\\?slug=)([a-z0-9]+-\\d+)/?(?:[?&#].*)?$");
    private static final Pattern NUMBERED = Pattern.compile(
            "^([a-zA-Z0-9][a-zA-Z0-9 '&.\\u2019-]*?)(?:\\s*[-#№]\\s*|\\s+)(\\d{1,10})$");
    public final String text;
    public final String slug;
    public final boolean invalidLink;
    private final String normalized;

    public NexogramQrGiftQuery(String input) {
        text = input == null ? "" : input.trim().replaceAll("\\s+", " ");
        Matcher link = NFT.matcher(text);
        boolean isLink = link.matches();
        String candidate = isLink ? link.group(1) : text;
        Matcher numbered = NUMBERED.matcher(candidate);
        String parsed = null;
        if (numbered.matches()) {
            String name = numbered.group(1).replaceAll("[^a-zA-Z0-9]", "");
            long number = Long.parseLong(numbered.group(2));
            if (!name.isEmpty() && name.length() <= 96 && number > 0 && number <= Integer.MAX_VALUE) {
                parsed = name + "-" + number;
            }
        }
        slug = parsed;
        invalidLink = parsed == null && (isLink || text.contains("/") || text.contains("://"));
        normalized = normalize(text);
    }

    public boolean matches(String title, String candidateSlug) {
        if (invalidLink) return false;
        if (slug != null) return slug.equalsIgnoreCase(candidateSlug) || normalized.equals(normalize(title));
        return normalized.isEmpty() || normalize(title).contains(normalized) || normalize(candidateSlug).contains(normalized);
    }

    private static String normalize(String s) {
        if (s == null) return "";
        String lower = s.toLowerCase(Locale.ROOT).replace('ё', 'е');
        StringBuilder compact = new StringBuilder(lower.length());
        for (int i = 0; i < lower.length(); i++) {
            char c = lower.charAt(i);
            if (Character.isLetterOrDigit(c)) compact.append(c);
        }
        return compact.toString();
    }

    /** Unowned or plain gifts decorate only the local QR and the exported image. */
    public static boolean canSync(boolean collectible, boolean inOwnersList, boolean burnedOrRefunded) {
        return collectible && inOwnersList && !burnedOrRefunded;
    }

    public static String localKey(long userId, long peerId) {
        return "nexogram_qr_gift_" + userId + "_" + peerId;
    }

    public static final class Pages {
        private final HashSet<String> seen = new HashSet<>();
        private String next = "";

        public String next() {
            return next;
        }

        public boolean advance(String offset) {
            next = next != null && offset != null && !offset.isEmpty() && seen.add(offset) ? offset : null;
            return next != null;
        }
    }
}
