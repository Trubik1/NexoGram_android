package com.radolyn.ayugram.nexogram;

import org.junit.Test;
import static org.junit.Assert.*;

public class NexogramQrExportTest {
    @Test public void oldPatternCannotStartAnExportAndNewFrameIsConsumedOnce() {
        NexogramQrExport queue = new NexogramQrExport();
        Object old = new Object(), selected = new Object();
        Runnable send = () -> {};
        queue.await(selected, send);
        assertFalse(queue.frame(old));
        assertNull(queue.take(selected));
        assertTrue(queue.frame(selected));
        assertFalse(queue.frame(selected));
        assertNull(queue.take(old));
        assertSame(send, queue.take(selected));
        assertNull(queue.take(selected));
        assertFalse(queue.cancel());
    }

    @Test public void switchingGiftOrClosingTheScreenDropsEvenAPostedExport() {
        NexogramQrExport queue = new NexogramQrExport();
        Object first = new Object(), second = new Object();
        Runnable save = () -> {};
        queue.await(first, () -> fail("cancelled"));
        assertTrue(queue.frame(first));
        queue.await(second, save);
        assertNull(queue.take(first));
        assertFalse(queue.frame(first));
        assertTrue(queue.frame(second));
        assertTrue(queue.cancel());
        assertNull(queue.take(second));
        assertFalse(queue.frame(second));
    }

    @Test public void aRefreshCannotExportThePreviousCodeOrFallBackToAnotherFeeMode() {
        assertNull(NexogramQrExport.readyLink(false, "new", "old", null, null));
        assertNull(NexogramQrExport.readyLink(true, "base", "base", "free", null));
        assertNull(NexogramQrExport.readyLink(true, "base", "base", "new", "old"));
        assertNull(NexogramQrExport.readyLink(false, null, null, "free", "free"));
        assertEquals("new", NexogramQrExport.readyLink(false, "new", "new", "free", "free"));
        assertEquals("free", NexogramQrExport.readyLink(true, "base", "base", "free", "free"));
    }

    @Test public void aReadyModelIsFullyVisibleInAnExportEvenOnItsFirstFrame() {
        assertEquals(1f, NexogramQrExport.modelOpacity(true, true, 0), 0);
        assertEquals(0f, NexogramQrExport.modelOpacity(true, false, 1), 0);
        assertEquals(.25f, NexogramQrExport.modelOpacity(false, true, .25f), 0);
        assertEquals(1f, NexogramQrExport.modelOpacity(false, true, 2), 0);
        assertEquals(0f, NexogramQrExport.modelOpacity(false, false, .6f), 0);
    }
}
