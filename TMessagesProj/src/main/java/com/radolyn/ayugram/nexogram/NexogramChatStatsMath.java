package com.radolyn.ayugram.nexogram;

import java.util.Locale;

/**
 * Pure math and Russian formatting helpers for Chat Analysis charts and share cards.
 * Zero Android dependencies; covered by NexogramOnlineAndStatsTest.
 */
public final class NexogramChatStatsMath {

    private static final String[] WD_SHORT = new String[]{"Пн", "Вт", "Ср", "Чт", "Пт", "Сб", "Вс"};
    private static final String[] WD_LONG = new String[]{
            "Понедельник", "Вторник", "Среда", "Четверг", "Пятница", "Суббота", "Воскресенье"
    };
    private static final String[] MONTH_SHORT = new String[]{
            "янв", "фев", "мар", "апр", "май", "июн", "июл", "авг", "сен", "окт", "ноя", "дек"
    };
    private static final String[] MONTH_LONG = new String[]{
            "Январь", "Февраль", "Март", "Апрель", "Май", "Июнь",
            "Июль", "Август", "Сентябрь", "Октябрь", "Ноябрь", "Декабрь"
    };

    private NexogramChatStatsMath() {
    }

    public static String formatPercent(int count, int total) {
        if (total <= 0 || count <= 0) {
            return "0%";
        }
        double pct = (count * 100.0) / total;
        return String.format(Locale.US, "%.1f%%", pct);
    }

    public static String formatCountSpaced(int value) {
        boolean neg = value < 0;
        String s = String.valueOf(neg ? -((long) value) : value);
        StringBuilder sb = new StringBuilder(s.length() + 4);
        if (neg) sb.append('-');
        int len = s.length();
        for (int i = 0; i < len; i++) {
            if (i > 0 && (len - i) % 3 == 0) {
                sb.append(' ');
            }
            sb.append(s.charAt(i));
        }
        return sb.toString();
    }

    public static float[] buildPercentages(int[] counts) {
        if (counts == null || counts.length == 0) {
            return new float[0];
        }
        int total = 0;
        for (int c : counts) {
            if (c > 0) total += c;
        }
        float[] out = new float[counts.length];
        if (total <= 0) return out;
        for (int i = 0; i < counts.length; i++) {
            out[i] = Math.max(0, counts[i]) * 100f / total;
        }
        return out;
    }

    public static String formatWeekdayShort(int index) {
        if (index < 0 || index >= WD_SHORT.length) return "";
        return WD_SHORT[index];
    }

    public static String formatWeekdayLong(int index) {
        if (index < 0 || index >= WD_LONG.length) return "";
        return WD_LONG[index];
    }

    public static String formatWeekdaySummary(int[] weekdays, int index) {
        if (weekdays == null || weekdays.length == 0 || index < 0 || index >= weekdays.length) {
            return "";
        }
        int total = 0;
        for (int v : weekdays) {
            if (v > 0) total += v;
        }
        int count = Math.max(0, weekdays[index]);
        String shortDay = formatWeekdayShort(index);
        if (total <= 0) {
            return shortDay + " · 0 сообщ. (0%)";
        }
        String pctStr = formatPercent(count, total);
        double avg = total / (double) weekdays.length;
        int deltaPct = avg > 0 ? (int) Math.round((count - avg) * 100.0 / avg) : 0;
        String deltaStr = deltaPct >= 0
                ? ("+" + deltaPct + "% к среднему")
                : (deltaPct + "% к среднему");
        return shortDay + " · " + formatCountSpaced(count) + " сообщ. (" + pctStr + ") · " + deltaStr;
    }

    private static int[] parseYearMonth(String yyyyMm) {
        if (yyyyMm == null || yyyyMm.length() < 7 || yyyyMm.charAt(4) != '-') {
            return null;
        }
        try {
            int year = Integer.parseInt(yyyyMm.substring(0, 4));
            int month = Integer.parseInt(yyyyMm.substring(5, 7));
            if (month < 1 || month > 12) return null;
            return new int[]{year, month};
        } catch (NumberFormatException ignored) {
            return null;
        }
    }

    public static String formatRussianMonthShort(String yyyyMm) {
        int[] ym = parseYearMonth(yyyyMm);
        if (ym == null) return yyyyMm != null ? yyyyMm : "";
        int yy = ym[0] % 100;
        return String.format(Locale.US, "%s '%02d", MONTH_SHORT[ym[1] - 1], yy);
    }

    public static String formatRussianMonthLong(String yyyyMm) {
        int[] ym = parseYearMonth(yyyyMm);
        if (ym == null) return yyyyMm != null ? yyyyMm : "";
        return MONTH_LONG[ym[1] - 1] + " " + ym[0];
    }

    public static String formatMonthSummary(String[] labels, int[] counts, int index) {
        if (labels == null || counts == null || index < 0 || index >= labels.length || index >= counts.length) {
            return "";
        }
        int total = 0;
        for (int c : counts) {
            if (c > 0) total += c;
        }
        int count = Math.max(0, counts[index]);
        String title = formatRussianMonthLong(labels[index]);
        String pctStr = formatPercent(count, total);
        String base = title + " · " + formatCountSpaced(count) + " сообщ. (" + pctStr + ")";
        if (index > 0 && counts[index - 1] > 0) {
            int prev = counts[index - 1];
            int momPct = (int) Math.round((count - prev) * 100.0 / prev);
            String momStr = momPct >= 0 ? ("+" + momPct + "% к прошлому") : (momPct + "% к прошлому");
            return base + " · " + momStr;
        }
        return base;
    }
}
