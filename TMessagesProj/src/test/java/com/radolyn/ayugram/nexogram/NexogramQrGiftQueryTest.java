package com.radolyn.ayugram.nexogram;

import org.junit.Test;
import static org.junit.Assert.*;

public class NexogramQrGiftQueryTest {
    @Test public void acceptsNftLinksSlugsAndDisplayNames() {
        for (String input : new String[]{"PlushPepe-1234", "Plush Pepe #1234", "Plush Pepe 1234", "Plush Pepe №1234",
                "https://t.me/nft/PlushPepe-1234?foo=1", "t.me/nft/PlushPepe-1234/",
                "tg://nft?slug=PlushPepe-1234", "Plush Pepe-001234"}) {
            assertEquals(input, "PlushPepe-1234", new NexogramQrGiftQuery(input).slug);
        }
        assertEquals("SantaHat-42", new NexogramQrGiftQuery("Santa Hat #42").slug);
    }

    @Test public void freeTextFiltersCollectionsWithoutNeedingOwnership() {
        NexogramQrGiftQuery query = new NexogramQrGiftQuery("  pLuSh    PePe  ");
        assertNull(query.slug);
        assertTrue(query.matches("Plush Pepe", null));
        assertTrue(query.matches(null, "PlushPepe-1"));
        assertFalse(query.matches("Plush Cat", null));
        assertTrue(new NexogramQrGiftQuery("елка").matches("Ёлка", null));
        assertTrue(new NexogramQrGiftQuery("").matches(null, null));
    }

    @Test public void numberedGiftNameStillMatchesAnOrdinaryCatalogItem() {
        NexogramQrGiftQuery query = new NexogramQrGiftQuery("Happy 2026");
        assertEquals("Happy-2026", query.slug);
        assertTrue(query.matches("Happy 2026", null));
        assertFalse(query.matches("Happy", "Happy-2025"));
        assertTrue(query.matches("Happy", "Happy-2026"));
    }

    @Test public void invalidLinksAreNotSentAsArbitrarySlugs() {
        for (String input : new String[]{"https://wrong.example/nft/A-2", "t.me/nft/Pepe-0",
                "https://t.me/nft/", "tg://nft?slug=Pepe-2/extra", "PlushPepe-123456789012345"}) {
            assertNull(input, new NexogramQrGiftQuery(input).slug);
        }
    }

    @Test public void onlyOwnedCollectiblesCanBeSavedToATelegramProfile() {
        assertTrue(NexogramQrGiftQuery.canSync(true, true, false));
        assertFalse(NexogramQrGiftQuery.canSync(true, false, false));
        assertFalse(NexogramQrGiftQuery.canSync(false, true, false));
        assertFalse(NexogramQrGiftQuery.canSync(true, true, true));
    }

    @Test public void localDesignCannotLeakAcrossAccountsOrPeers() {
        String key = NexogramQrGiftQuery.localKey(111, -1234);
        assertNotEquals(key, NexogramQrGiftQuery.localKey(222, -1234));
        assertNotEquals(key, NexogramQrGiftQuery.localKey(111, 1234));
    }

    @Test public void pagesStopAtTheEndOrIfTheServerRepeatsAnOffset() {
        NexogramQrGiftQuery.Pages pages = new NexogramQrGiftQuery.Pages();
        assertEquals("", pages.next());
        assertTrue(pages.advance("two"));
        assertEquals("two", pages.next());
        assertTrue(pages.advance("three"));
        assertFalse(pages.advance("two"));
        assertNull(pages.next());
        assertFalse(new NexogramQrGiftQuery.Pages().advance(null));
        assertFalse(new NexogramQrGiftQuery.Pages().advance(""));
    }
}
