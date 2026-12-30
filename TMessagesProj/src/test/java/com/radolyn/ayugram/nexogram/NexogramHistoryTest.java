package com.radolyn.ayugram.nexogram;

import org.junit.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import static org.junit.Assert.*;

public class NexogramHistoryTest {
    @Test public void excludesTemporarySecretServiceAndScheduledMessages() {
        assertTrue(NexogramHistory.keep(true, 81, -20, false, false, false, 0, 0));
        assertFalse(NexogramHistory.keep(false, 81, -20, false, false, false, 0, 0));
        assertFalse(NexogramHistory.keep(true, -1, 21, false, false, false, 0, 0));
        assertFalse(NexogramHistory.keep(true, 81, 0, false, false, false, 0, 0));
        assertFalse(NexogramHistory.keep(true, 81, 21, true, false, false, 0, 0));
        assertFalse(NexogramHistory.keep(true, 81, 21, false, true, false, 0, 0));
        assertFalse(NexogramHistory.keep(true, 81, 21, false, false, true, 0, 0));
        assertFalse(NexogramHistory.keep(true, 81, 21, false, false, false, 10, 0));
        assertFalse(NexogramHistory.keep(true, 81, 21, false, false, false, 0, Integer.MAX_VALUE));
    }

    @Test public void emptyCloudFallbackCannotEraseCaptionOrMedia() {
        assertEquals("текст", NexogramHistory.enrich("текст", ""));
        assertEquals("текст", NexogramHistory.enrich(null, "текст"));
        assertEquals("photo", NexogramHistory.enrich("photo", "other"));
        assertEquals("original", NexogramHistory.enrich("original", "another"));
        assertEquals("", NexogramHistory.enrich(null, null));
        assertEquals("  ", NexogramHistory.enrich("", "  "));
    }

    @Test public void editsNeedARealChange() {
        assertFalse(NexogramHistory.changed(null, ""));
        assertFalse(NexogramHistory.changed("a", "a"));
        assertTrue(NexogramHistory.changed("a", null));
        assertTrue(NexogramHistory.changed("a", "b"));
    }

    @Test public void jumpNeverGuessesAnAccountOrAnUnsignedDialog() {
        assertTrue(NexogramHistory.canJump(42,42,7,5,true,true));
        assertTrue(NexogramHistory.canJump(42,42,-7,8,false,false));
        assertFalse(NexogramHistory.canJump(42,0,7,5,true,true));
        assertFalse(NexogramHistory.canJump(42,88,7,5,true,true));
        assertFalse(NexogramHistory.canJump(42,42,7,5,true,false));
        assertFalse(NexogramHistory.canJump(42,42,0,5,true,true));
        assertFalse(NexogramHistory.canJump(42,42,Long.MIN_VALUE,5,false,true));
        assertFalse(NexogramHistory.canJump(42,42,-7,-5,false,true));
    }

    @Test public void jumpIncludesTheExactCopyBeyondPageEdgesWithoutWideningThePage() {
        List<Integer> loaded = Arrays.asList(10,9,8);
        NexogramHistory.Window target = NexogramHistory.missingTarget(loaded, i -> i, 3, 92);
        assertEquals(92, target.first);
        assertEquals(92, target.last);
        assertNull(NexogramHistory.missingTarget(loaded, i -> i, 3, 9));
        assertNull(NexogramHistory.missingTarget(loaded, i -> i, 3, -1));
        assertNull(NexogramHistory.missingTarget(loaded, i -> i, 0, 7));
        assertEquals(42, NexogramHistory.missingTarget(Collections.<Integer>emptyList(), i -> i, 3, 42).first);
    }

    @Test public void initialPageIncludesTheMostRecentDeletionAndSkipsPendingIds() {
        NexogramHistory.Window w = NexogramHistory.window(Arrays.asList(-5, 0, 71, 68), i -> i, 0, 0, 0, false);
        assertEquals(68, w.first);
        assertEquals(Integer.MAX_VALUE, w.last);
        assertNull(NexogramHistory.window(Collections.<Integer>emptyList(), i -> i, 0, 0, 0, false));
        assertEquals(1, NexogramHistory.window(Collections.<Integer>emptyList(), i -> i, 0, 0, 0, true).first);
    }

    @Test public void pageEdgesAndGapsDoNotStealTheAdjacentPage() {
        List<Integer> ids = Arrays.asList(70, 60);
        NexogramHistory.Window older = NexogramHistory.window(ids, i -> i, 0, 75, 120, false);
        assertEquals(60, older.first);
        assertEquals(74, older.last);
        NexogramHistory.Window newer = NexogramHistory.window(ids, i -> i, 1, 52, 120, false);
        assertEquals(53, newer.first);
        assertEquals(70, newer.last);
        assertEquals(70, NexogramHistory.window(ids, i -> i, 2, 0, 120, false).last);
        assertEquals(Integer.MAX_VALUE, NexogramHistory.window(ids, i -> i, 2, 0, 70, false).last);
        assertEquals(70, NexogramHistory.window(ids, i -> i, 3, 92, 0, false).last);
        assertEquals(60, NexogramHistory.window(ids, i -> i, 4, 0, 0, false).first);
        assertEquals(1, NexogramHistory.window(ids, i -> i, 0, 75, 120, true).first);
        assertNull(NexogramHistory.window(ids, i -> i, 1, Integer.MAX_VALUE, 0, false));
    }

    @Test public void bothDirectionsMergeOnlyOnceWithoutMutatingTheTelegramPage() {
        List<Integer> live = Arrays.asList(-2, 30, 20, -1, 10);
        List<Integer> ghosts = Arrays.asList(25, 30, 31, 25, 5, 0, -3);
        List<Integer> matched = new ArrayList<>();
        assertEquals(Arrays.asList(-2, 31, 30, 25, 20, -1, 10, 5),
                NexogramHistory.merge(live, ghosts, i -> i, false, matched::add));
        assertEquals(Collections.singletonList(30), matched);
        assertEquals(Arrays.asList(-2, 30, 20, -1, 10), live);
        assertEquals(Arrays.asList(5, 10, 20, 25, 30, 31), NexogramHistory.merge(
                Arrays.asList(10, 20, 30), ghosts, i -> i, true, v -> {}));
    }

    @Test public void searchFoldsCaseAndNormalizesRussianAndUnicode() {
        assertEquals("елка no1", NexogramHistory.searchable("ЁЛка №１"));
        assertEquals(NexogramHistory.searchable("май"), NexogramHistory.searchable("Май"));
        assertEquals("", NexogramHistory.searchable(null));
    }

    @Test public void cloudCursorSourcesDoNotMixModesOrServers() {
        assertNotEquals(NexogramHistory.source("https://a", true, false), NexogramHistory.source("https://a", false, true));
        assertNotEquals(NexogramHistory.source("https://a", true, true), NexogramHistory.source("https://b", true, true));
        assertEquals(NexogramHistory.source("https://a", true, true), NexogramHistory.source("https://a/", true, true));
    }
}
