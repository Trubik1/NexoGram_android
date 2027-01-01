package com.radolyn.ayugram.nexogram;

import java.text.SimpleDateFormat;
import java.util.Calendar;
import java.util.Date;
import java.util.Locale;
import java.util.TimeZone;

/**
 * Pure time-calculation, validation, and formatting logic for
 * server-side scheduled online sessions (/api/v1/scheduled-online).
 * Zero Android dependencies; covered by NexogramOnlineAndStatsTest.
 */
public final class NexogramScheduledOnlineLogic {

    private NexogramScheduledOnlineLogic() {
    }

    /**
     * Computes the next upcoming epoch-seconds timestamp for (hour:minute).
     * If today's (hour:minute) is already in the past (<= nowMs + 10s), picks tomorrow.
     */
    public static long computeNextOccurrenceSec(int hour, int minute, long nowMs, TimeZone tz) {
        Calendar cal = Calendar.getInstance(tz != null ? tz : TimeZone.getDefault());
        cal.setTimeInMillis(nowMs);
        cal.set(Calendar.HOUR_OF_DAY, Math.max(0, Math.min(23, hour)));
        cal.set(Calendar.MINUTE, Math.max(0, Math.min(59, minute)));
        cal.set(Calendar.SECOND, 0);
        cal.set(Calendar.MILLISECOND, 0);
        if (cal.getTimeInMillis() <= nowMs + 10_000L) {
            cal.add(Calendar.DAY_OF_MONTH, 1);
        }
        return cal.getTimeInMillis() / 1000L;
    }

    public static String validate(long executeAtUnixSec, long nowSec, int durationSec) {
        if (executeAtUnixSec <= nowSec + 10L) {
            return "Выберите время в будущем";
        }
        if (durationSec < 10 || durationSec > 7200) {
            return "Длительность должна быть от 10 сек до 2 часов";
        }
        return null;
    }

    public static String formatDurationShort(long durationSec) {
        if (durationSec < 60L) {
            return durationSec + " сек";
        }
        long min = durationSec / 60L;
        long remSec = durationSec % 60L;
        if (remSec == 0L) {
            return min + " мин";
        }
        return min + " мин " + remSec + " сек";
    }

    public static String mapStatusRu(String status) {
        if (status == null) return "Неизвестно";
        String s = status.trim().toLowerCase(Locale.US);
        if ("pending".equals(s) || "scheduled".equals(s)) return "Ожидает";
        if ("running".equals(s) || "active".equals(s)) return "В сети";
        if ("done".equals(s) || "completed".equals(s)) return "Выполнено";
        if ("failed".equals(s) || "error".equals(s)) return "Ошибка";
        return status;
    }

    public static String formatTaskSummary(long executeAtUnixSec, long durationSec, String status, String label, TimeZone tz) {
        SimpleDateFormat sdf = new SimpleDateFormat("dd.MM HH:mm", Locale.getDefault());
        if (tz != null) {
            sdf.setTimeZone(tz);
        }
        StringBuilder sb = new StringBuilder();
        sb.append(sdf.format(new Date(executeAtUnixSec * 1000L)));
        sb.append(" • ").append(formatDurationShort(durationSec));
        sb.append(" • ").append(mapStatusRu(status));
        if (label != null && !label.trim().isEmpty()) {
            sb.append(" (").append(label.trim()).append(')');
        }
        return sb.toString();
    }
}
