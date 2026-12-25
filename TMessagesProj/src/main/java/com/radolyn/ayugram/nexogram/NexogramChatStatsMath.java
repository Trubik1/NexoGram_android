package com.radolyn.ayugram.nexogram;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Pure math and Russian formatting helpers for Chat Analysis charts and share cards.
 * Zero Android dependencies; covered by NexogramOnlineAndStatsTest.
 */
public final class NexogramChatStatsMath {

    public static final int MAX_HISTORY_LIMIT = 200_000;

    private static final String[] DAYPART_LABELS = new String[]{"Утро", "День", "Вечер", "Ночь"};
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

    /**
     * Classifies hour [0..23] into 0=Утро (06-11), 1=День (12-17), 2=Вечер (18-23), 3=Ночь (00-05).
     */
    public static int classifyDayPart(int hour) {
        int h = ((hour % 24) + 24) % 24;
        if (h >= 6 && h <= 11) return 0;
        if (h >= 12 && h <= 17) return 1;
        if (h >= 18) return 2;
        return 3;
    }

    public static String formatDayPartLabel(int index) {
        if (index < 0 || index >= DAYPART_LABELS.length) return "";
        return DAYPART_LABELS[index];
    }

    public static String formatDayPartSummary(int[] dayParts) {
        if (dayParts == null || dayParts.length < 4) return "Нет данных";
        int total = 0;
        int bestIdx = 0;
        for (int i = 0; i < 4; i++) {
            if (dayParts[i] > 0) total += dayParts[i];
            if (dayParts[i] > dayParts[bestIdx]) bestIdx = i;
        }
        if (total <= 0) return "Нет данных";
        int pct = Math.round(dayParts[bestIdx] * 100f / total);
        return DAYPART_LABELS[bestIdx] + " · " + pct + "% (" + formatCountSpaced(dayParts[bestIdx]) + ")";
    }

    public static List<String> extractEmojis(String text) {
        List<String> out = new ArrayList<>();
        if (text == null || text.isEmpty()) return out;
        int len = text.length();
        for (int i = 0; i < len; ) {
            int cp = text.codePointAt(i);
            int charCount = Character.charCount(cp);
            if (isEmojiCodePoint(cp)) {
                int end = i + charCount;
                while (end < len) {
                    int nextCp = text.codePointAt(end);
                    if (nextCp == 0xFE0F || (nextCp >= 0x1F3FB && nextCp <= 0x1F3FF)) {
                        end += Character.charCount(nextCp);
                    } else {
                        break;
                    }
                }
                out.add(text.substring(i, end));
                i = end;
            } else {
                i += charCount;
            }
        }
        return out;
    }

    private static boolean isEmojiCodePoint(int cp) {
        return (cp >= 0x1F300 && cp <= 0x1FAFF)
                || (cp >= 0x2600 && cp <= 0x27BF)
                || (cp >= 0x2300 && cp <= 0x23FF)
                || cp == 0x2B50
                || cp == 0x2B55;
    }

    public static String formatInitiatorSummary(int myStarts, int otherStarts, String peer) {
        int total = Math.max(0, myStarts) + Math.max(0, otherStarts);
        if (total <= 0) return "Нет данных";
        String peerName = (peer == null || peer.trim().isEmpty()) ? "Собеседник" : peer.trim();
        if (myStarts >= otherStarts) {
            int pct = Math.round(myStarts * 100f / total);
            return "Чаще начинаете Вы · " + pct + "% (" + myStarts + " из " + total + ")";
        }
        int pct = Math.round(otherStarts * 100f / total);
        return "Чаще начинает " + peerName + " · " + pct + "% (" + otherStarts + " из " + total + ")";
    }

    public static String formatEngagementRate(int activeDays, int totalMsgs) {
        if (activeDays <= 0 || totalMsgs <= 0) {
            return "0 сообщ./день";
        }
        double avg = totalMsgs / (double) activeDays;
        return String.format(Locale.US, "%.1f сообщ./день", avg);
    }

    public static String formatAvgCharsComparison(long myChars, int myCount, long otherChars, int otherCount, String peer) {
        int myAvg = myCount > 0 ? (int) Math.round(myChars / (double) myCount) : 0;
        int otherAvg = otherCount > 0 ? (int) Math.round(otherChars / (double) otherCount) : 0;
        String peerName = (peer == null || peer.trim().isEmpty()) ? "Собеседник" : peer.trim();
        if (myAvg == 0 && otherAvg == 0) {
            return "Нет текстовых данных";
        }
        if (myAvg >= otherAvg) {
            return "Вы пишете длиннее: " + myAvg + " симв. против " + otherAvg + " у " + peerName;
        }
        return peerName + " пишет длиннее: " + otherAvg + " симв. против " + myAvg + " у вас";
    }

    public static String formatReplySpeedComparison(long myMedSec, long otherMedSec, String peer) {
        if (myMedSec <= 0L || otherMedSec <= 0L) {
            return "Недостаточно диалогов";
        }
        if (myMedSec == otherMedSec) {
            return "Одинаковая скорость ответа";
        }
        String peerName = (peer == null || peer.trim().isEmpty()) ? "Собеседник" : peer.trim();
        if (myMedSec < otherMedSec) {
            double ratio = otherMedSec / (double) myMedSec;
            return String.format(Locale.US, "Вы отвечаете быстрее в %.1f×", ratio);
        }
        double ratio = myMedSec / (double) otherMedSec;
        return String.format(Locale.US, "%s отвечает быстрее в %.1f×", peerName, ratio);
    }

    public static String formatNightOwlScore(int nightMsgs, int totalMsgs) {
        if (totalMsgs <= 0) return "Нет данных";
        int pct = Math.round(Math.max(0, nightMsgs) * 100f / totalMsgs);
        if (pct >= 22) {
            return "Сова · " + pct + "%";
        }
        return "Дневной режим · " + pct + "%";
    }
}
