package com.radolyn.ayugram.nexogram;

import org.junit.Test;
import static com.radolyn.ayugram.nexogram.NexogramCoverRequest.Step.*;
import static org.junit.Assert.*;

public class NexogramCoverRequestTest {
    private final NexogramCoverRequest cover = new NexogramCoverRequest(2, "thumb.jpg");

    @Test public void cacheHitSkipsNetworkAndPublishesOnlyOnce() {
        assertTrue(cover.decoded(0xff001122));
        assertEquals(FINISHED, cover.step());
        assertFalse(cover.decoded(0xff112233));
        assertFalse(cover.onFile(2, "thumb.jpg", true));
    }

    @Test public void missingFileRequestsOnlyTheMatchingAccountAndThumbnail() {
        assertFalse(cover.decoded(0));
        assertEquals(DOWNLOAD, cover.step());
        assertFalse(cover.onFile(1, "thumb.jpg", true));
        assertFalse(cover.onFile(2, "song.mp3", true));
        assertTrue(cover.onFile(2, "thumb.jpg", true));
        assertEquals(READ_DOWNLOAD, cover.step());
        assertFalse(cover.onFile(2, "thumb.jpg", true));
        assertTrue(cover.decoded(0xffde9999));
    }

    @Test public void cancellationDropsLateEventsAndDecodedPixels() {
        cover.decoded(0);
        cover.cancel();
        assertFalse(cover.onFile(2, "thumb.jpg", true));
        assertFalse(cover.decoded(0xffde9999));
        assertEquals(CANCELLED, cover.step());

        NexogramCoverRequest decoding = new NexogramCoverRequest(2, "thumb.jpg");
        decoding.decoded(0);
        decoding.onFile(2, "thumb.jpg", true);
        decoding.cancel();
        assertFalse(decoding.decoded(0xffde9999));
    }

    @Test public void failedOrInvalidThumbFallsBackOnceThenStops() {
        for (boolean success : new boolean[]{true, false}) {
            NexogramCoverRequest request = new NexogramCoverRequest(2, "thumb.jpg");
            request.decoded(0);
            assertTrue(request.onFile(2, "thumb.jpg", success));
            if (success) assertFalse(request.decoded(0));
            assertEquals(EMBEDDED, request.step());
            assertFalse(request.decoded(0));
            assertEquals(FINISHED, request.step());
        }
    }

    @Test public void localTrackCanUseEmbeddedPictureWithoutAThumbnail() {
        NexogramCoverRequest local = new NexogramCoverRequest(2, null);
        local.decoded(0);
        assertEquals(EMBEDDED, local.step());
        assertTrue(local.decoded(0xffcc4400));
    }
}
