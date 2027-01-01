package com.radolyn.ayugram.nexogram;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

public class NexogramUpdateStateTest {

    @Test
    public void buildRangeHeader_onlyWhenPartialBytesExist() {
        assertNull(NexogramUpdateState.buildRangeHeader(0L));
        assertNull(NexogramUpdateState.buildRangeHeader(-5L));
        assertEquals("bytes=1024-", NexogramUpdateState.buildRangeHeader(1024L));
    }

    @Test
    public void resolveStartOffset_appendsOnlyOnHttp206() {
        assertEquals(4096L, NexogramUpdateState.resolveStartOffset(206, 4096L));
        assertEquals(0L, NexogramUpdateState.resolveStartOffset(200, 4096L));
        assertEquals(0L, NexogramUpdateState.resolveStartOffset(206, 0L));
    }

    @Test
    public void parseContentRangeTotal_handlesValidAndInvalidHeaders() {
        assertEquals(92094861L, NexogramUpdateState.parseContentRangeTotal("bytes 100-199/92094861"));
        assertEquals(92094861L, NexogramUpdateState.parseContentRangeTotal("bytes */92094861"));
        assertEquals(-1L, NexogramUpdateState.parseContentRangeTotal("bytes 0-10/*"));
        assertEquals(-1L, NexogramUpdateState.parseContentRangeTotal(null));
        assertEquals(-1L, NexogramUpdateState.parseContentRangeTotal("invalid"));
    }

    @Test
    public void retryBackoff_growsAndCaps() {
        assertEquals(1000L, NexogramUpdateState.retryBackoffMs(1));
        assertEquals(2000L, NexogramUpdateState.retryBackoffMs(2));
        assertEquals(4000L, NexogramUpdateState.retryBackoffMs(3));
        assertEquals(6000L, NexogramUpdateState.retryBackoffMs(4));
        assertEquals(8000L, NexogramUpdateState.retryBackoffMs(5));
        assertEquals(8000L, NexogramUpdateState.retryBackoffMs(9));
    }

    @Test
    public void lifecycle_pauseResumeRetryReadyAndCancel() {
        NexogramUpdateState state = new NexogramUpdateState();
        state.setRelease(73465, "13.4.6", "Changelog", "https://nexogram.onrender.com/api/v1/app/download");
        assertFalse(state.snapshot().isActiveOrSaved());

        state.markDownloading(10L * 1024 * 1024, 100L * 1024 * 1024);
        state.updateProgress(45L * 1024 * 1024, 100L * 1024 * 1024, 5L * 1024 * 1024);
        assertEquals(45, state.snapshot().percent());
        assertTrue(state.snapshot().statusLine().contains("45%"));
        assertTrue(state.snapshot().statusLine().contains("5.0 МБ/с"));

        state.markRetrying(2, "timeout");
        assertEquals(NexogramUpdateState.Status.RETRYING, state.snapshot().status);
        assertTrue(state.snapshot().statusLine().contains("2/5"));

        state.markPaused();
        assertEquals(NexogramUpdateState.Status.PAUSED, state.snapshot().status);
        assertEquals(45, state.snapshot().percent());
        assertTrue(state.snapshot().statusLine().contains("Пауза"));

        state.markReady("/tmp/update.apk", 100L * 1024 * 1024);
        assertEquals(NexogramUpdateState.Status.READY, state.snapshot().status);
        assertEquals(100, state.snapshot().percent());
        assertEquals("/tmp/update.apk", state.snapshot().apkPath);

        state.resetToIdle();
        assertEquals(NexogramUpdateState.Status.IDLE, state.snapshot().status);
        assertEquals(0L, state.snapshot().downloadedBytes);
        assertFalse(state.snapshot().isActiveOrSaved());
    }

    @Test
    public void restorePartial_preservesProgressForSameVersionAndResetsForNewVersion() {
        NexogramUpdateState state = new NexogramUpdateState();
        state.setRelease(73465, "13.4.6", "Notes", "url");
        state.restorePartial(25L * 1024 * 1024, 100L * 1024 * 1024);
        assertEquals(NexogramUpdateState.Status.PAUSED, state.snapshot().status);
        assertEquals(25, state.snapshot().percent());

        // Switching to a newer version resets saved partial progress
        state.setRelease(73475, "13.4.7", "New notes", "url2");
        assertEquals(NexogramUpdateState.Status.IDLE, state.snapshot().status);
        assertEquals(0L, state.snapshot().downloadedBytes);
    }

    @Test
    public void sameOriginGuardPreventsTokenLeakToExternalHosts() {
        assertTrue(NexogramUpdateState.isSameOriginAsCloud(
                "https://nexogram.onrender.com/api/v1/app/download",
                "https://nexogram.onrender.com"));
        assertTrue(NexogramUpdateState.isSameOriginAsCloud(
                "https://NEXOGram.onrender.com:443/api/v1/app/download",
                "https://nexogram.onrender.com/"));
        assertFalse(NexogramUpdateState.isSameOriginAsCloud(
                "https://github.com/Trubik1/NexoGram_android/releases/download/v1/app.apk",
                "https://nexogram.onrender.com"));
        assertFalse(NexogramUpdateState.isSameOriginAsCloud(
                "http://nexogram.onrender.com/api/v1/app/download",
                "https://nexogram.onrender.com"));
        assertFalse(NexogramUpdateState.isSameOriginAsCloud(
                "https://nexogram.onrender.com.evil.example/api/v1/app/download",
                "https://nexogram.onrender.com"));
        assertFalse(NexogramUpdateState.isSameOriginAsCloud(null, "https://nexogram.onrender.com"));
    }
}
