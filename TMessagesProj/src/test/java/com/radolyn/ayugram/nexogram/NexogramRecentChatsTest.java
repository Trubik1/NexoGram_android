package com.radolyn.ayugram.nexogram;

import org.junit.Test;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import static org.junit.Assert.*;

public class NexogramRecentChatsTest {

    @Test
    public void pushFrontDeduplicatesAndCapsAtMax() {
        List<Long> list = Collections.emptyList();
        list = NexogramRecentChats.pushFront(list, 100L, 3);
        list = NexogramRecentChats.pushFront(list, -200L, 3);
        list = NexogramRecentChats.pushFront(list, 300L, 3);
        assertEquals(Arrays.asList(300L, -200L, 100L), list);

        // Re-opening 100L moves it to the top without duplicates
        list = NexogramRecentChats.pushFront(list, 100L, 3);
        assertEquals(Arrays.asList(100L, 300L, -200L), list);

        // Opening a 4th chat evicts the oldest
        list = NexogramRecentChats.pushFront(list, 400L, 3);
        assertEquals(Arrays.asList(400L, 100L, 300L), list);
    }

    @Test
    public void ignoresZeroDialogIds() {
        List<Long> list = NexogramRecentChats.pushFront(Arrays.asList(10L, 20L), 0L, 5);
        assertEquals(Arrays.asList(10L, 20L), list);
    }

    @Test
    public void serializeAndParseRoundTripSafely() {
        List<Long> orig = Arrays.asList(123L, -456L, 789L);
        String raw = NexogramRecentChats.serialize(orig);
        assertEquals("123,-456,789", raw);
        assertEquals(orig, NexogramRecentChats.parse(raw, 10));
        assertEquals(Arrays.asList(123L, -456L), NexogramRecentChats.parse("123,bad,0,-456,123,789", 2));
        assertTrue(NexogramRecentChats.parse("", 10).isEmpty());
    }

    @Test
    public void ghostModeDropsOnlinePacketsInsteadOfSendingOfflineTimestamp() {
        assertTrue(NexogramOnlineStatusPolicy.shouldDropOnlinePacket(true, true, false, false));
        assertTrue(NexogramOnlineStatusPolicy.shouldDropOnlinePacket(false, false, false, false));
        assertFalse(NexogramOnlineStatusPolicy.shouldDropOnlinePacket(true, true, false, true));
        assertFalse(NexogramOnlineStatusPolicy.shouldDropOnlinePacket(false, true, false, false));
        assertFalse(NexogramOnlineStatusPolicy.shouldDropOnlinePacket(false, false, true, false));
    }
}
