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
        out.add(new SlideMeta(KIND_BALANCE, "КТО БОЛЬШЕ ПИШЕТ"));
        if (hasReplyTimes) {
            out.add(new SlideMeta(KIND_REPLIES, "СКОРОСТЬ ОТВЕТА"));
        }
        if (hasStyle) {
            out.add(new SlideMeta(KIND_STYLE, "СТИЛЬ И РИТМ"));
        }
        out.add(new SlideMeta(KIND_STREAK, "СЕРИИ И ПАУЗЫ"));
        out.add(new SlideMeta(KIND_HOURS, "КОГДА ОБЩАЕТЕСЬ"));
        out.add(new SlideMeta(KIND_WEEKDAYS, "ДНИ НЕДЕЛИ"));
        if (hasMonthly) {
            out.add(new SlideMeta(KIND_MONTHS, "ПО МЕСЯЦАМ"));
        }
        if (hasMyPhrases || hasOtherPhrases || hasTopWords || hasLongest || hasMedia) {
            out.add(new SlideMeta(KIND_TOP, "ГЛАВНЫЕ ФРАЗЫ И СЛОВА"));
        }
        out.add(new SlideMeta(KIND_OUTRO, "ГОТОВО"));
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

    public static boolean isLightSlide(int kind) {
        return kind == KIND_TOP || kind == KIND_OUTRO;
    }
}
