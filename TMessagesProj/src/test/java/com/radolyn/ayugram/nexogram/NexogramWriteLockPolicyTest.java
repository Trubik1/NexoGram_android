package com.radolyn.ayugram.nexogram;

import org.junit.Test;
import java.util.Calendar;
import static org.junit.Assert.*;

public class NexogramWriteLockPolicyTest {
    @Test public void evaluatesForeverTimerAndExpiredLocks() {
        long now = 1_700_000_000_000L;
        assertTrue(NexogramWriteLockPolicy.isLocked(NexogramWriteLockPolicy.LOCK_FOREVER, now));
        assertTrue(NexogramWriteLockPolicy.isLocked(now + 60_000L, now));
        assertFalse(NexogramWriteLockPolicy.isLocked(now - 1L, now));
        assertFalse(NexogramWriteLockPolicy.isLocked(NexogramWriteLockPolicy.LOCK_UNLOCKED, now));
    }

    @Test public void handlesQuietHoursWrapAroundAndSameDay() {
        assertFalse(NexogramWriteLockPolicy.isInQuietHours(false, 23, 8, 2));
        assertTrue(NexogramWriteLockPolicy.isInQuietHours(true, 23, 8, 23));
        assertTrue(NexogramWriteLockPolicy.isInQuietHours(true, 23, 8, 3));
        assertFalse(NexogramWriteLockPolicy.isInQuietHours(true, 23, 8, 8));
        assertFalse(NexogramWriteLockPolicy.isInQuietHours(true, 23, 8, 15));
        assertTrue(NexogramWriteLockPolicy.isInQuietHours(true, 9, 18, 12));
        assertFalse(NexogramWriteLockPolicy.isInQuietHours(true, 9, 18, 18));
        assertFalse(NexogramWriteLockPolicy.isInQuietHours(true, 10, 10, 10));
    }

    @Test public void computesNextMorningStrictlyInFuture() {
        Calendar c = Calendar.getInstance();
        c.set(2026, Calendar.DECEMBER, 30, 22, 15, 0);
        c.set(Calendar.MILLISECOND, 0);
        long next = NexogramWriteLockPolicy.untilNextMorningMs(c.getTimeInMillis(), 8);
        assertTrue(next > c.getTimeInMillis());
        Calendar out = Calendar.getInstance();
        out.setTimeInMillis(next);
        assertEquals(31, out.get(Calendar.DAY_OF_MONTH));
        assertEquals(8, out.get(Calendar.HOUR_OF_DAY));
        assertEquals(0, out.get(Calendar.MINUTE));
    }

    @Test public void formatsRemainingHumanReadable() {
        long now = 10_000_000L;
        assertEquals("навсегда", NexogramWriteLockPolicy.formatRemaining(-1L, now));
        assertEquals("разблокировано", NexogramWriteLockPolicy.formatRemaining(now, now));
        assertEquals("15 мин", NexogramWriteLockPolicy.formatRemaining(now + 15 * 60_000L, now));
        assertEquals("2 ч", NexogramWriteLockPolicy.formatRemaining(now + 120 * 60_000L, now));
        assertEquals("1 ч 30 мин", NexogramWriteLockPolicy.formatRemaining(now + 90 * 60_000L, now));
        assertEquals("тихие часы", NexogramWriteLockPolicy.formatRemaining(NexogramWriteLockPolicy.LOCK_QUIET_ONLY, now));
    }

    @Test public void quietOnlyLockFollowsScheduleAndForeverIgnoresSchedule() {
        long now = 1_700_000_000_000L;
        assertTrue(NexogramWriteLockPolicy.isLockedNow(NexogramWriteLockPolicy.LOCK_QUIET_ONLY, now, true, 23, 8, 2));
        assertFalse(NexogramWriteLockPolicy.isLockedNow(NexogramWriteLockPolicy.LOCK_QUIET_ONLY, now, true, 23, 8, 12));
        assertFalse(NexogramWriteLockPolicy.isLockedNow(NexogramWriteLockPolicy.LOCK_QUIET_ONLY, now, false, 23, 8, 2));
        assertTrue(NexogramWriteLockPolicy.isLockedNow(NexogramWriteLockPolicy.LOCK_FOREVER, now, false, 23, 8, 12));
        assertFalse(NexogramWriteLockPolicy.isLockedNow(now - 10, now, true, 23, 8, 2));
    }

    @Test public void approvalExpiresWhenTheForwardBatchReturnsOrThrows() {
        NexogramWriteLockPolicy.Approval scope = new NexogramWriteLockPolicy.Approval();
        scope.run(-100, () -> {
            assertTrue(scope.allows(-100));
            assertFalse(scope.allows(101));
            scope.run(101, () -> assertFalse(scope.allows(-100)));
            assertTrue(scope.allows(-100));
        });
        assertFalse(scope.allows(-100));
        assertThrows(IllegalStateException.class, () -> scope.run(-100, () -> { throw new IllegalStateException(); }));
        assertFalse(scope.allows(-100));
    }
}
