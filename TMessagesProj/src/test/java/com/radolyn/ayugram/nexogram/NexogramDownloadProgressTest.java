package com.radolyn.ayugram.nexogram;

import org.junit.Test;
import static org.junit.Assert.*;

public class NexogramDownloadProgressTest {
    private static final long MB = 1024L * 1024;
    private static final long TTL = NexogramDownloadProgress.IDLE_MS;
    private final NexogramDownloadProgress<Object> progress = new NexogramDownloadProgress<>();
    private final Object a = new String("same"), b = new String("same");

    @Test public void hidingThePillDoesNotCancelAnythingOrSuppressFutureTransfers() {
        progress.update(a, 100, MB, 0);
        long dismissed = progress.snapshot(1, op -> true).generation;
        assertFalse(progress.snapshot(1, op -> true).visibleAfter(dismissed));
        progress.update(a, 500, MB, 30);
        assertEquals(500, progress.snapshot(30, op -> true).loaded);
        assertFalse(progress.snapshot(30, op -> true).visibleAfter(dismissed));
        progress.update(b, 5, MB, 31);
        assertTrue(progress.snapshot(32, op -> true).visibleAfter(dismissed));
        assertFalse(progress.snapshot(32, op -> op == a).visibleAfter(dismissed));
        progress.finish(a);
        progress.finish(b);
        assertFalse(progress.snapshot(33, op -> true).visibleAfter(0));
        progress.update(a, 1, MB, 34);
        assertTrue(progress.snapshot(34, op -> true).visibleAfter(dismissed));
    }

    @Test public void actualBytesExpireEvenWhenTheSameProgressRepeats() {
        progress.update(a, 16 * MB, 17 * MB, 100);
        progress.update(a, 16 * MB, 17 * MB, 100 + TTL - 1);
        assertEquals(1, progress.snapshot(100 + TTL - 1, op -> true).refreshInMs);
        assertEquals(0, progress.snapshot(100 + TTL, op -> true).count);
        progress.update(a, 16 * MB, 17 * MB, 200 + TTL);
        assertEquals(0, progress.snapshot(200 + TTL, op -> true).count);
        progress.update(a, 16 * MB + 1, 17 * MB, 201 + TTL);
        assertEquals(1, progress.snapshot(201 + TTL, op -> true).count);
    }

    @Test public void staleCallbackCannotRemoveRestartedTransfer() {
        progress.update(a, 5, MB, 100);
        progress.update(b, 10, 2 * MB, 101);
        progress.finish(a);
        NexogramDownloadProgress.Snapshot result = progress.snapshot(102, op -> op == b);
        assertEquals(1, result.count);
        assertEquals(10, result.loaded);
        assertEquals(2 * MB, result.total);
        progress.finish(b);
        assertEquals(0, progress.snapshot(102, op -> true).count);
    }

    @Test public void pausedPreloadedAndFinishedOperationsNeverContribute() {
        progress.update(a, 99, MB, 100);
        progress.update(b, 50, MB, 120);
        NexogramDownloadProgress.Snapshot both = progress.snapshot(140, op -> true);
        assertEquals(2, both.count);
        assertEquals(149, both.loaded);
        assertEquals(TTL - 40, both.refreshInMs);
        assertEquals(50, progress.snapshot(140, op -> op != a).loaded);
        progress.update(b, MB, MB, 141);
        assertEquals(0, progress.snapshot(142, op -> op != a).count);
        progress.update(a, 0, MB, 160);
        progress.update(b, 20, 128 * 1024, 160);
        assertEquals(0, progress.snapshot(160, op -> true).count);
    }

    @Test public void activeTransferNeverKeepsAnIdleNeighbourVisible() {
        progress.update(a, 90, MB, 0);
        progress.update(b, 30, MB, TTL - 100);
        NexogramDownloadProgress.Snapshot now = progress.snapshot(TTL, op -> true);
        assertEquals(1, now.count);
        assertEquals(30, now.loaded);
        assertEquals(TTL - 100, now.refreshInMs);
    }
}
