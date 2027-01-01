package com.radolyn.ayugram.nexogram;

import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Pure parsing, formatting, and cache-TTL logic for Fragment & NFT Gift floor prices.
 * Zero Android dependencies; covered by NexogramFloorPriceTest.
 */
public final class NexogramFloorPriceLogic {

    // Keep the action as a CharSequence so TextUtils.concat preserves its ButtonSpan.
    public static CharSequence[] giftRow(String price, CharSequence market) {
        return new CharSequence[]{price, " ", market};
    }

    public static final long CACHE_TTL_MS = 5 * 60_000L;

    private static final Pattern STATUS_PATTERN = Pattern.compile(
            "tm-section-header-status[^>]*>([^<]+)<",
            Pattern.CASE_INSENSITIVE
    );
    private static final Pattern TON_VALUE_PATTERN = Pattern.compile(
            "icon-ton[^>]*>\\s*([0-9][0-9.,]*)",
            Pattern.CASE_INSENSITIVE
    );
    private static final Pattern FIAT_DESC_PATTERN = Pattern.compile(
            "table-cell-desc[^>]*>\\s*(?:&nbsp;)?\\s*([^<]+)<",
            Pattern.CASE_INSENSITIVE
    );

    public static final class FragmentPriceResult {
        public final String statusLabel;
        public final String tonFormatted;
        public final String fiatFormatted;

        public FragmentPriceResult(String statusLabel, String tonFormatted, String fiatFormatted) {
            this.statusLabel = statusLabel == null ? "" : statusLabel;
            this.tonFormatted = tonFormatted == null ? "" : tonFormatted;
            this.fiatFormatted = fiatFormatted == null ? "" : fiatFormatted;
        }

        public String toDisplayString() {
            if (!tonFormatted.isEmpty()) {
                StringBuilder sb = new StringBuilder(tonFormatted);
                if (!fiatFormatted.isEmpty()) {
                    sb.append(" (").append(fiatFormatted).append(")");
                }
                if (!statusLabel.isEmpty()) {
                    sb.append(" • ").append(statusLabel);
                }
                return sb.toString();
            }
            if ("Занят".equals(statusLabel)) {
                return "Не продаётся";
            }
            if (!statusLabel.isEmpty()) {
                return statusLabel;
            }
            return "Не удалось определить";
        }
    }

    private NexogramFloorPriceLogic() {
    }

    public static boolean isCacheValid(long fetchedAtMs, long nowMs) {
        return fetchedAtMs > 0L && nowMs >= fetchedAtMs && (nowMs - fetchedAtMs) <= CACHE_TTL_MS;
    }

    public static String buildFragmentUrl(boolean isUsername, String raw) {
        if (raw == null) return null;
        String clean = raw.trim();
        if (clean.isEmpty()) return null;
        if (isUsername) {
            if (clean.startsWith("@")) clean = clean.substring(1);
            clean = clean.trim();
            if (clean.isEmpty()) return null;
            return "https://fragment.com/username/" + clean;
        } else {
            String digits = clean.replaceAll("[^0-9]", "");
            if (digits.isEmpty()) return null;
            return "https://fragment.com/number/" + digits;
        }
    }

    public static FragmentPriceResult parseFragmentHtml(String html) {
        if (html == null || html.trim().isEmpty()) {
            return new FragmentPriceResult("", "", "");
        }
        String rawStatus = extractFirst(STATUS_PATTERN, html);
        String statusRu = mapFragmentStatus(rawStatus);

        String tonRaw = extractFirst(TON_VALUE_PATTERN, html);
        String tonFormatted = tonRaw.isEmpty() ? "" : (tonRaw + " TON");

        String fiatRaw = extractFirst(FIAT_DESC_PATTERN, html).replace("&nbsp;", " ").trim();
        if (!fiatRaw.startsWith("~") && !fiatRaw.startsWith("$") && !fiatRaw.isEmpty()) {
            fiatRaw = "";
        }

        return new FragmentPriceResult(statusRu, tonFormatted, fiatRaw);
    }

    private static String mapFragmentStatus(String raw) {
        if (raw == null) return "";
        String low = raw.trim().toLowerCase(Locale.US);
        if (low.contains("for sale") || low.contains("available")) {
            return "В продаже";
        }
        if (low.contains("auction")) {
            return "На аукционе";
        }
        if (low.contains("sold") || low.contains("taken") || low.contains("unavailable")) {
            return "Занят";
        }
        return raw.trim();
    }

    private static String extractFirst(Pattern p, String text) {
        Matcher m = p.matcher(text);
        if (m.find() && m.groupCount() >= 1 && m.group(1) != null) {
            return m.group(1).trim();
        }
        return "";
    }

    public static String formatGiftFloor(long minStars, long minNanoTon) {
        if (minStars <= 0L && minNanoTon <= 0L) {
            return "Нет лотов на маркете";
        }
        StringBuilder sb = new StringBuilder("от ");
        if (minStars > 0L) {
            sb.append(formatGroupedInt(minStars)).append(" ★");
        }
        if (minNanoTon > 0L) {
            double ton = minNanoTon / 1_000_000_000.0;
            DecimalFormatSymbols syms = new DecimalFormatSymbols(Locale.US);
            DecimalFormat df = new DecimalFormat("0.00", syms);
            String tonStr = df.format(ton);
            if (minStars > 0L) {
                sb.append(" (").append(tonStr).append(" TON)");
            } else {
                sb.append(tonStr).append(" TON");
            }
        }
        return sb.toString();
    }

    private static String formatGroupedInt(long v) {
        String s = Long.toString(v);
        if (s.length() <= 3) return s;
        StringBuilder sb = new StringBuilder();
        int cnt = 0;
        for (int i = s.length() - 1; i >= 0; i--) {
            sb.append(s.charAt(i));
            cnt++;
            if (cnt % 3 == 0 && i > 0) {
                sb.append(' ');
            }
        }
        return sb.reverse().toString();
    }
}
