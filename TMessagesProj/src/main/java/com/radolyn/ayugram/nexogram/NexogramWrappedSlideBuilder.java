package com.radolyn.ayugram.nexogram;

import java.util.ArrayList;
import java.util.List;

/**
 * Pure slide ordering and navigation logic for the Year-in-Review ("Итоги")
 * swipeable chat summary viewer. Covered by NexogramWrappedSlidesTest.
 */
public final class NexogramWrappedSlideBuilder {

    public static final int KIND_INTRO = 0;
    public static final int KIND_BALANCE = 1;
    public static final int KIND_REPLIES = 2;
    public static final int KIND_STREAK = 3;
    public static final int KIND_HOURS = 4;
    public static final int KIND_WEEKDAYS = 5;
    public static final int KIND_MONTHS = 6;
    public static final int KIND_TOP = 7;
    public static final int KIND_OUTRO = 8;
    public static final int KIND_STYLE = 9;

    public static final class SlideMeta {
        public final int kind;
        public final String eyebrow;

        public SlideMeta(int kind, String eyebrow) {
            this.kind = kind;
            this.eyebrow = eyebrow;
        }
    }

    private NexogramWrappedSlideBuilder() {
    }

    public static List<SlideMeta> buildOrder(
            boolean hasReplyTimes,
            boolean hasMedia,
            boolean hasMonthly,
            boolean hasMyPhrases,
            boolean hasOtherPhrases,
            boolean hasTopWords,
            boolean hasLongest
    ) {
        return buildOrder(hasReplyTimes, false, hasMedia, hasMonthly, hasMyPhrases, hasOtherPhrases, hasTopWords, hasLongest);
    }

    public static List<SlideMeta> buildOrder(
            boolean hasReplyTimes,
            boolean hasStyle,
            boolean hasMedia,
            boolean hasMonthly,
            boolean hasMyPhrases,
            boolean hasOtherPhrases,
            boolean hasTopWords,
            boolean hasLongest
    ) {
        List<SlideMeta> out = new ArrayList<>();
        out.add(new SlideMeta(KIND_INTRO, "ИТОГИ ЧАТА"));
        out.add(new SlideMeta(KIND_BALANCE, "БАЛАНС ПЕРЕПИСКИ"));
        if (hasReplyTimes) {
            out.add(new SlideMeta(KIND_REPLIES, "СКОРОСТЬ ОТВЕТА"));
        }
        if (hasStyle) {
            out.add(new SlideMeta(KIND_STYLE, "СТИЛЬ И РИТМ"));
        }
        out.add(new SlideMeta(KIND_STREAK, "СЕРИИ И ПАУЗЫ"));
        out.add(new SlideMeta(KIND_HOURS, "ВРЕМЯ ОБЩЕНИЯ"));
        out.add(new SlideMeta(KIND_WEEKDAYS, "ДНИ НЕДЕЛИ"));
        if (hasMonthly) {
            out.add(new SlideMeta(KIND_MONTHS, "ПО МЕСЯЦАМ"));
        }
        if (hasMyPhrases || hasOtherPhrases || hasTopWords || hasLongest || hasMedia) {
            out.add(new SlideMeta(KIND_TOP, "ДЕТАЛИ РАЗГОВОРА"));
        }
        out.add(new SlideMeta(KIND_OUTRO, "ВАШ РИТМ"));
        return out;
    }

    public static int resolveTapAction(float normalizedX) {
        return normalizedX < 0.30f ? -1 : 1;
    }

    public static int clampIndex(int idx, int count) {
        if (count <= 0) return 0;
        if (idx < 0) return 0;
        if (idx >= count) return count - 1;
        return idx;
    }

    public static String describePace(int nightMsgs, int totalMsgs, int maxStreakDays) {
        if (totalMsgs > 0 && (nightMsgs * 100.0 / totalMsgs) >= 22.0) {
            return "Ночной дуэт";
        }
        if (maxStreakDays >= 14) {
            return "Серия без пропусков";
        }
        if (totalMsgs >= 20000) {
            return "Неразлучный чат";
        }
        if (totalMsgs >= 5000) {
            return "Плотный ритм";
        }
        return "Живое общение";
    }

    public static String formatSlideCounter(int index, int total) {
        if (total <= 0) return "0 / 0";
        int clamped = clampIndex(index, total);
        return (clamped + 1) + " / " + total;
    }

    public static float computeSlideProgress(int index, int total) {
        if (total <= 0) return 0f;
        int clamped = clampIndex(index, total);
        return (clamped + 1) / (float) total;
    }

    // Background endpoints, silhouette, ink and secondary ink. No composited text.
    private static final int[][] PALETTES = {
            {0xff17191c, 0xff25292e, 0xff393c40, 0xfffff8e9, 0xffd0cdc6},
            {0xff171c32, 0xff272f4a, 0xff394365, 0xfff3f5ff, 0xffcbd3ee},
            {0xff102822, 0xff173932, 0xff265047, 0xfff6f7e9, 0xffceded3},
            {0xff301923, 0xff482431, 0xff633345, 0xfffff2e7, 0xffebcfd1},
            {0xfff6f2e9, 0xffebe4d6, 0xffdcd2bf, 0xff211e1a, 0xff50493f}
    };

    static int tone(int kind, int index) {
        return PALETTES[isLightSlide(kind) ? 4 : kind % 4][index];
    }

    static int peak(int[] values) {
        int best = 0;
        for (int i = 1; i < values.length; i++) if (values[i] > values[best]) best = i;
        return best;
    }

    static String duration(long sec) {
        if (sec < 60) return sec + " с";
        if (sec < 3600) return sec / 60 + " мин";
        if (sec < 86400) return sec / 3600 + " ч";
        return sec / 86400 + " дн";
    }

    static float[] heights(int[] counts) {
        float[] result = new float[counts.length];
        if (counts.length == 0) return result;
        int maximum = counts[peak(counts)];
        if (maximum > 0) {
            for (int i = 0; i < counts.length; i++) result[i] = Math.max(0, counts[i]) / (float) maximum;
        }
        return result;
    }

    static int pageAt(float progress, int total) {
        return clampIndex(Math.round(progress * (total - 1)), total);
    }

    static String word(long count, String one, String few, String many) {
        long ending = count % 100;
        if (ending >= 11 && ending <= 14) return many;
        if (count % 10 == 1) return one;
        return count % 10 >= 2 && count % 10 <= 4 ? few : many;
    }

    static String messages(long n) {
        return word(n, "сообщение", "сообщения", "сообщений");
    }

    static String days(long n) {
        return word(n, "день", "дня", "дней");
    }

    static String chatTitle(String title, boolean hidden) {
        if (hidden || title == null) return "Наш чат";
        String clean = title.replace('\n',' ').replace('\r',' ').trim();
        return clean.isEmpty() ? "Наш чат" : clean;
    }

    // Only numerical fields may leave the report when private sharing is selected.
    static String safeSummary(int total, int mine, int active, int streak) {
        return "Итоги чата · NexoGram\n" + total + " " + messages(total)
                + "\nОт меня — " + mine + "\nНа связи — " + active + " " + days(active)
                + "\nЛучшая серия — " + streak + " " + days(streak);
    }

    static int breakAt(String text, int limit) {
        int end = Math.min(text.length(), Math.max(0, limit));
        if (end == text.length()) return end;
        int space = text.lastIndexOf(' ', end);
        if (space > end / 2) return space;
        if (end > 0 && Character.isHighSurrogate(text.charAt(end - 1))) end--;
        return end > 0 ? end : Character.charCount(text.codePointAt(0));
    }

    static float scrollProgress(int index, float offset, int total) {
        return total <= 1 ? 0f : Math.max(0f, Math.min(1f, (index + offset) / (total - 1)));
    }

    public static boolean isLightSlide(int kind) {
        return kind == KIND_TOP || kind == KIND_OUTRO;
    }
}
