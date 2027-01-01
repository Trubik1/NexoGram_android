package com.radolyn.ayugram.nexogram;

import org.junit.Test;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import static org.junit.Assert.*;

public class NexogramQrGiftPagesTest {
    @Test public void neverExceedsServerLimitOrLosesAnyOfTheCollections() {
        for (int limit : new int[]{0, 1, 2, 5, Integer.MAX_VALUE}) {
            List<Long> ids = new ArrayList<>();
            for (long i = 1; i <= 163; i++) ids.add(i);
            NexogramQrGiftPages pages = new NexogramQrGiftPages(ids, limit);
            List<Long> shown = new ArrayList<>();
            while (pages.hasMore()) {
                assertTrue(pages.ids().size() >= 1);
                assertTrue(pages.ids().size() <= Math.max(1, Math.min(5, limit)));
                assertEquals("", pages.offset());
                shown.addAll(pages.ids());
                pages.advance(null);
            }
            assertEquals(ids, shown);
            assertNull(pages.offset());
        }
    }

    @Test public void emptyOrDuplicateIdsNeverProduceInvalidRequests() {
        NexogramQrGiftPages empty = new NexogramQrGiftPages(Collections.emptyList(), 5);
        assertFalse(empty.hasMore());
        assertTrue(empty.ids().isEmpty());
        assertFalse(empty.useSingleCollections());
        NexogramQrGiftPages pages = new NexogramQrGiftPages(Arrays.asList(0L, 4L, 4L, null, 2L, -1L), 5);
        assertEquals(Arrays.asList(4L, 2L, -1L), pages.ids());
    }

    @Test public void rotatesCollectionsAndKeepsOffsetsPrivateToEachBatch() {
        NexogramQrGiftPages p = new NexogramQrGiftPages(Arrays.asList(1L, 2L, 3L), 2);
        p.advance("abc");
        assertEquals(Arrays.asList(3L), p.ids());
        assertEquals("", p.offset());
        p.advance("abc");
        assertEquals(Arrays.asList(1L, 2L), p.ids());
        assertEquals("abc", p.offset());
        p.advance("abc");
        assertEquals(Arrays.asList(3L), p.ids());
        assertEquals("abc", p.offset());
        p.advance("");
        assertFalse(p.hasMore());
    }

    @Test public void failedMergedRequestCanOnlyFallBackOnceAndNeverReusesMergedOffset() {
        NexogramQrGiftPages p = new NexogramQrGiftPages(Arrays.asList(11L, 12L, 13L, 14L, 15L), 2);
        p.advance("a");
        p.advance("b");
        p.advance("single");
        assertTrue(p.useSingleCollections());
        assertFalse(p.useSingleCollections());
        for (long i = 11; i <= 15; i++) {
            assertEquals(Collections.singletonList(i), p.ids());
            assertEquals(i == 15 ? "single" : "", p.offset());
            p.advance(null);
        }
        assertFalse(p.hasMore());
    }
}
