package com.radolyn.ayugram.nexogram;

import java.util.Calendar;

/**
 * Pure scheduling & lock policy for Nexogram "Chat Write Lock" (#1361).
 */
public final class NexogramWriteLockPolicy {

    /** Stored in preferences when a chat is locked indefinitely until manually unlocked. */
    public static final long LOCK_FOREVER = -1L;
    /** Locked only during the global quiet-hours schedule. */
    public static final long LOCK_QUIET_ONLY = -2L;
    public static final long LOCK_UNLOCKED = 0L;

    private NexogramWriteLockPolicy() {}

    // Limit a confirmation to the synchronous send batch, even when it throws.
    static final class Approval {
        private final ThreadLocal<Long> destination = new ThreadLocal<>();

        boolean allows(long peer) {
            Long current = destination.get();
            return current != null && current == peer;
        }

        void run(long peer, Runnable action) {
            Long previous = destination.get();
            destination.set(peer);
            try {
                action.run();
            } finally {
                if (previous == null) destination.remove();
                else destination.set(previous);
            }
        }
    }

    public static boolean isLocked(long lockedUntilMs, long nowMs) {
        if (lockedUntilMs == LOCK_FOREVER) return true;
        return lockedUntilMs > 0L && nowMs < lockedUntilMs;
    }

    public static boolean isLockedNow(long lockedUntilMs, long nowMs,
                                      boolean quietEnabled, int startHour, int endHour, int currentHour) {
        if (lockedUntilMs == LOCK_FOREVER) return true;
        if (lockedUntilMs == LOCK_QUIET_ONLY) {
            return isInQuietHours(quietEnabled, startHour, endHour, currentHour);
        }
        return lockedUntilMs > 0L && nowMs < lockedUntilMs;
    }

    public static boolean isInQuietHours(boolean enabled, int startHour, int endHour, int currentHour) {
        if (!enabled) return false;
        int s = ((startHour % 24) + 24) % 24;
        int e = ((endHour % 24) + 24) % 24;
        int h = ((currentHour % 24) + 24) % 24;
        if (s == e) return false;
        if (s < e) {
            return h >= s && h < e;
        }
        // Wraps past midnight (e.g. 23 -> 8)
        return h >= s || h < e;
    }

    public static long untilNextMorningMs(long nowMs, int morningHour) {
        Calendar cal = Calendar.getInstance();
        cal.setTimeInMillis(nowMs);
        cal.set(Calendar.MINUTE, 0);
        cal.set(Calendar.SECOND, 0);
        cal.set(Calendar.MILLISECOND, 0);
        int target = Math.max(0, Math.min(23, morningHour));
        cal.set(Calendar.HOUR_OF_DAY, target);
        if (cal.getTimeInMillis() <= nowMs) {
            cal.add(Calendar.DAY_OF_YEAR, 1);
        }
        return cal.getTimeInMillis();
    }

    public static String formatRemaining(long lockedUntilMs, long nowMs) {
        if (lockedUntilMs == LOCK_FOREVER) return "навсегда";
        if (lockedUntilMs == LOCK_QUIET_ONLY) return "тихие часы";
        long remMs = lockedUntilMs - nowMs;
        if (remMs <= 0L) return "разблокировано";
        long mins = Math.max(1L, (remMs + 59_999L) / 60_000L);
        if (mins < 60L) return mins + " мин";
        long hours = mins / 60L;
        long m = mins % 60L;
        return m == 0 ? (hours + " ч") : (hours + " ч " + m + " мин");
    }
}
