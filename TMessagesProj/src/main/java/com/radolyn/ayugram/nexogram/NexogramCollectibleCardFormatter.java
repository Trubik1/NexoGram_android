package com.radolyn.ayugram.nexogram;

import java.net.URI;
import java.util.Calendar;
import java.util.TimeZone;

/**
 * Pure formatting and color-selection logic for the Collectible Username / Phone Card.
 * Zero Android dependencies; covered by NexogramCollectibleCardTest.
 */
public final class NexogramCollectibleCardFormatter {

    public static final int DEFAULT_CARD_BG = 0xFF141519;

    private static final String[] MONTHS_GENITIVE = new String[]{
            "января", "февраля", "марта", "апреля", "мая", "июня",
            "июля", "августа", "сентября", "октября", "ноября", "декабря"
    };

    private NexogramCollectibleCardFormatter() {
    }

    public static String formatHeadline(boolean isUsername, String raw) {
        String s = raw == null ? "" : raw.trim();
        if (s.isEmpty()) return "";
        if (isUsername) {
            return s.startsWith("@") ? s : ("@" + s);
        }
        return s.startsWith("+") ? s : ("+" + s);
    }

    public static String formatSubtitle(boolean isUsername) {
        return isUsername ? "Коллекционный юзернейм" : "Коллекционный номер";
    }

    public static String formatAssignedLabel(String ownerName) {
        String s = ownerName == null ? "" : ownerName.trim();
        return s.isEmpty() ? "Привязан к аккаунту" : ("Привязан к " + s);
    }

    public static String formatPurchaseDate(int purchaseDateSec, TimeZone tz) {
        if (purchaseDateSec <= 0) {
            return "Не указано";
        }
        Calendar cal = Calendar.getInstance(tz != null ? tz : TimeZone.getDefault());
        cal.setTimeInMillis(purchaseDateSec * 1000L);
        int day = cal.get(Calendar.DAY_OF_MONTH);
        int month = cal.get(Calendar.MONTH);
        int year = cal.get(Calendar.YEAR);
        String monthName = (month >= 0 && month < 12) ? MONTHS_GENITIVE[month] : String.valueOf(month + 1);
        return day + " " + monthName + " " + year;
    }

    public static String formatPrice(String cryptoFormatted, String fiatFormatted) {
        String c = cryptoFormatted == null ? "" : cryptoFormatted.trim();
        // Strip leading/trailing "TON" token since the UI renders the TON diamond icon next to it
        c = c.replace("TON", "").trim();
        String f = fiatFormatted == null ? "" : fiatFormatted.trim();
        if (c.isEmpty() && f.isEmpty()) {
            return "Не указано";
        }
        if (c.isEmpty()) {
            return f;
        }
        if (f.isEmpty()) {
            return c;
        }
        return c + " ≈ " + f;
    }

    public static String formatOwnerValue(String ownerHandle, String ownerName, String fragmentUrl) {
        String h = ownerHandle == null ? "" : ownerHandle.trim();
        if (!h.isEmpty()) {
            return h.startsWith("@") ? h : ("@" + h);
        }
        String n = ownerName == null ? "" : ownerName.trim();
        if (!n.isEmpty()) {
            return n;
        }
        if (fragmentUrl != null && !fragmentUrl.trim().isEmpty()) {
            try {
                String host = URI.create(fragmentUrl.trim()).getHost();
                if (host != null && !host.isEmpty()) {
                    return host.startsWith("www.") ? host.substring(4) : host;
                }
            } catch (Throwable ignored) {
            }
        }
        return "fragment.com";
    }

    public static String formatPrimaryButtonLabel(boolean isUsername) {
        return isUsername ? "Скопировать ссылку" : "Скопировать номер";
    }

    public static int resolveCardBaseColor(boolean hasProfileColor, int profileColor1) {
        if (hasProfileColor && profileColor1 != 0) {
            return profileColor1;
        }
        return DEFAULT_CARD_BG;
    }

    public static int resolveCardBaseColorWithCollectible(
            boolean hasCollectibleColor,
            int collectibleColor1,
            boolean hasProfileColor,
            int profileColor1
    ) {
        if (hasCollectibleColor && collectibleColor1 != 0) {
            return collectibleColor1;
        }
        return resolveCardBaseColor(hasProfileColor, profileColor1);
    }

    public static boolean isValidFragmentUrl(String url) {
        if (url == null || url.trim().isEmpty()) return false;
        try {
            URI uri = URI.create(url.trim());
            String host = uri.getHost();
            if (host == null) return false;
            String h = host.toLowerCase();
            if (h.startsWith("www.")) h = h.substring(4);
            return "fragment.com".equals(h) || "t.me".equals(h);
        } catch (Throwable ignored) {
            return false;
        }
    }

    public static String formatColorHex(int argb) {
        return String.format("#%06X", (argb & 0x00FFFFFF));
    }
}
