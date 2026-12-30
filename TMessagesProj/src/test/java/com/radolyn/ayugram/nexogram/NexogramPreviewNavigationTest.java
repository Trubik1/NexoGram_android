package com.radolyn.ayugram.nexogram;

import org.junit.Test;
import static org.junit.Assert.*;

public class NexogramPreviewNavigationTest {
    private static final String HOME = "https://example.org/a";
    private static final String OTHER = "https://example.com/b";
    private final NexogramPreviewNavigation nav = new NexogramPreviewNavigation(HOME);

    @Test public void redirectsDoNotInheritGestureOrCountTheSameStartTwice() {
        assertTrue(nav.started(HOME));
        for (int i = 0; i < NexogramPreviewNavigation.MAX_REDIRECTS; i++) {
            assertTrue(nav.request(true, true));
            assertTrue(nav.started(i % 2 == 0 ? OTHER : HOME));
        }
        assertFalse(nav.request(false, true));
        assertTrue(nav.stopOnce());
        assertFalse(nav.stopOnce());
        assertFalse(nav.started(OTHER));
        assertTrue(nav.request(true, false));
        assertTrue(nav.started(OTHER));
        assertEquals(OTHER, nav.current());
    }

    @Test public void repeatedScriptReloadsWithoutOverrideAreBoundedAndBackResetsTheLimit() {
        assertTrue(nav.started(HOME));
        for (int i = 0; i < NexogramPreviewNavigation.MAX_REDIRECTS; i++) {
            assertTrue(nav.started(OTHER));
            nav.visited(OTHER);
        }
        assertFalse(nav.started(HOME));
        assertTrue(nav.stopOnce());
        nav.userNavigation();
        assertTrue(nav.started(HOME));
        assertEquals(HOME, nav.current());
    }

    @Test public void multipleServerRedirectsBeforeFirstPageStartAreAlsoBounded() {
        for (int i = 0; i < NexogramPreviewNavigation.MAX_REDIRECTS; i++) {
            assertTrue(nav.request(false, true));
        }
        assertFalse(nav.request(false, false));
    }

    @Test public void actionsUseTheLatestSafeHistoryEntryAndIgnoreLateEventsAfterStop() {
        assertTrue(nav.started(HOME));
        for (int i = 0; i < 50; i++) {
            assertTrue(nav.request(true, false));
            assertTrue(nav.started(OTHER));
        }
        nav.visited(OTHER + "#news");
        assertFalse(nav.started("file:///private"));
        nav.visited("javascript:void(0)");
        assertEquals(OTHER + "#news", nav.current());
        nav.stopOnce();
        nav.visited(HOME);
        assertEquals(OTHER + "#news", nav.current());
    }
}
