package com.radolyn.ayugram.nexogram;

import org.junit.Test;
import org.telegram.tgnet.TLRPC;

import static org.junit.Assert.*;

public class NexogramElapsedTimeTest {
    private static final int NOW = 1_800_000_000;

    @Test public void showsOfflineOnlyWhenTelegramSuppliesTheExactTime() {
        TLRPC.TL_user user = new TLRPC.TL_user();
        user.status = new TLRPC.TL_userStatusOffline();
        user.status.expires = NOW - 600;
        assertTrue(NexogramElapsedTime.canShowLastSeen(user, false, NOW));
        assertFalse(NexogramElapsedTime.canShowLastSeen(user, true, NOW));
        user.status.expires = NOW + 1;
        assertFalse(NexogramElapsedTime.canShowLastSeen(user, false, NOW));
        user.status.expires = 0;
        assertFalse(NexogramElapsedTime.canShowLastSeen(user, false, NOW));
    }

    @Test public void neverEstimatesHiddenLastSeen() {
        TLRPC.TL_user user = new TLRPC.TL_user();
        assertFalse(NexogramElapsedTime.canShowLastSeen(user, false, NOW));
        for (TLRPC.UserStatus status : new TLRPC.UserStatus[] {
                new TLRPC.TL_userStatusRecently(), new TLRPC.TL_userStatusLastWeek(), new TLRPC.TL_userStatusLastMonth() }) {
            user.status = status;
            for (int expires : new int[]{-100, 0, NOW - 10}) {
                user.status.expires = expires;
                assertFalse(NexogramElapsedTime.canShowLastSeen(user, false, NOW));
            }
        }
    }

    @Test public void expiredOnlineStatusMayBeShownForRealUsers() {
        TLRPC.TL_user user = new TLRPC.TL_user();
        user.status = new TLRPC.TL_userStatusOnline();
        user.status.expires = NOW - 1;
        assertTrue(NexogramElapsedTime.canShowLastSeen(user, false, NOW));
        user.bot = true;
        assertFalse(NexogramElapsedTime.canShowLastSeen(user, false, NOW));
        user.bot = false;
        user.deleted = true;
        assertFalse(NexogramElapsedTime.canShowLastSeen(user, false, NOW));
    }

    @Test public void sentDoesNotMeanQueuedScheduledFailedOrInTheFuture() {
        TLRPC.TL_message message = new TLRPC.TL_message();
        assertFalse(NexogramElapsedTime.canShowSent(message, NOW, true, false));
        message.date = NOW;
        assertTrue(NexogramElapsedTime.canShowSent(message, NOW, true, false));
        assertFalse(NexogramElapsedTime.canShowSent(message, NOW, false, false));
        assertFalse(NexogramElapsedTime.canShowSent(message, NOW, true, true));
        message.date = NOW + 10;
        assertFalse(NexogramElapsedTime.canShowSent(message, NOW, true, false));
        TLRPC.TL_messageService service = new TLRPC.TL_messageService();
        service.date = NOW;
        assertFalse(NexogramElapsedTime.canShowSent(service, NOW, true, false));
    }

    @Test public void refreshesAtTheNextVisibleBoundary() {
        int[][] cases = {{0, 1}, {14, 1}, {59, 1}, {60, 60}, {61, 59}, {599, 1}, {600, 60},
                {3599, 1}, {3600, 3600}, {3601, 3599}, {86399, 1}, {86400, 3600}};
        for (int[] pair : cases) {
            assertEquals("age: " + pair[0], pair[1], NexogramElapsedTime.nextUpdateSeconds(NOW - pair[0], NOW));
        }
        assertEquals(0, NexogramElapsedTime.nextUpdateSeconds(0, NOW));
        assertEquals(0, NexogramElapsedTime.nextUpdateSeconds(NOW + 1, NOW));
    }
}
