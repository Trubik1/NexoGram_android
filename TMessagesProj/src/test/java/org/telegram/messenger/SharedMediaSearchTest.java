package org.telegram.messenger;

import org.junit.Test;
import org.telegram.tgnet.RequestDelegate;
import org.telegram.tgnet.TLRPC;

import static org.junit.Assert.*;

public class SharedMediaSearchTest {
    private static final long ME = 5_000_000_000L;
    private static final long THEM = 8_000_000_000L;
    private final TLRPC.TL_messages_search req = new TLRPC.TL_messages_search();
    private RequestDelegate reply;
    private int sent;
    private int delivered;
    private TLRPC.messages_Messages result;
    private TLRPC.TL_error failure;

    private SharedMediaSearch begin(long dialog, long author) {
        req.limit = 50;
        req.q = "July";
        req.peer = new TLRPC.TL_inputPeerUser();
        req.filter = new TLRPC.TL_inputMessagesFilterDocument();
        TLRPC.TL_inputPeerUser peer = new TLRPC.TL_inputPeerUser();
        peer.user_id = author;
        SharedMediaSearch search = new SharedMediaSearch(req, dialog, author, ME, peer);
        search.start((request, callback) -> {
            reply = callback;
            return ++sent;
        }, (response, error) -> {
            delivered++;
            failure = error;
            result = (TLRPC.messages_Messages) response;
        });
        return search;
    }

    private static TLRPC.Message message(int id, boolean outgoing) {
        TLRPC.TL_message m = new TLRPC.TL_message();
        m.out = outgoing;
        m.id = id;
        return m;
    }

    private static TLRPC.messages_Messages page(TLRPC.Message... messages) {
        TLRPC.messages_Messages p = new TLRPC.TL_messages_messagesSlice();
        p.count = 300;
        java.util.Collections.addAll(p.messages, messages);
        return p;
    }

    private static TLRPC.TL_error error(int code, String text) {
        TLRPC.TL_error error = new TLRPC.TL_error();
        error.code = code;
        error.text = text;
        return error;
    }

    @Test public void privateChatsFilterDirectionWithoutCombiningFromAndMediaOnServer() {
        begin(THEM, THEM);
        assertNull(req.from_id);
        assertNull(req.saved_reaction);
        assertEquals(0, req.flags & 9);
        assertTrue(req.filter instanceof TLRPC.TL_inputMessagesFilterDocument);
        reply.run(page(message(130, true), message(124, false), message(122, true)), null);
        assertEquals(1, delivered);
        assertEquals(1, result.messages.size());
        assertEquals(124, result.messages.get(0).id);
        assertEquals(0, result.count); // never report the total for both people
    }

    @Test public void laterPageCanContainTheFirstMatchingVoice() {
        begin(THEM, ME);
        reply.run(page(message(100, false), message(81, false)), null);
        assertEquals(2, sent);
        assertEquals(0, delivered);
        assertEquals(81, req.offset_id);
        assertEquals("July", req.q);
        reply.run(page(message(76, true), message(55, false)), null);
        assertEquals(1, delivered);
        assertEquals(76, result.messages.get(0).id);
    }

    @Test public void repeatedPageCannotLoopOrReturnAnotherPersonsMedia() {
        req.offset_id = 70;
        begin(THEM, THEM);
        reply.run(page(message(72, true), message(70, true)), null);
        assertEquals(1, sent);
        assertTrue(result.messages.isEmpty());
    }

    @Test public void finalAndEmptyPagesDoNotRetry() {
        begin(THEM, ME);
        TLRPC.messages_Messages last = new TLRPC.TL_messages_messages();
        last.messages.add(message(88, false));
        reply.run(last, null);
        assertEquals(1, sent);
        assertTrue(result.messages.isEmpty());
        assertNull(failure);
    }

    @Test public void groupKeepsServerFilterUntilAnUnsupportedCombination() {
        req.flags = 2;
        req.top_msg_id = 309;
        begin(-100, THEM);
        assertEquals(THEM, req.from_id.user_id);
        reply.run(null, error(400, "FROM_PEER_INVALID"));
        assertEquals(2, sent);
        assertNull(req.from_id);
        assertEquals(2, req.flags);
        assertEquals(309, req.top_msg_id);
        TLRPC.Message mine = message(42, true);
        mine.from_id = new TLRPC.TL_peerUser();
        mine.from_id.user_id = ME;
        TLRPC.Message theirs = message(33, false);
        theirs.from_id = new TLRPC.TL_peerUser();
        theirs.from_id.user_id = THEM;
        reply.run(page(mine, theirs), null);
        assertEquals(1, result.messages.size());
        assertSame(theirs, result.messages.get(0));
    }

    @Test public void stopOnRealNetworkOrPermissionErrors() {
        begin(-100, THEM);
        reply.run(null, error(420, "FLOOD_WAIT_10"));
        assertEquals(1, sent);
        assertEquals("FLOOD_WAIT_10", failure.text);
    }

    @Test public void changingAuthorCancelsTheCurrentContinuationAndIgnoresLateReplies() {
        SharedMediaSearch search = begin(THEM, ME);
        reply.run(page(message(66, false)), null);
        assertEquals(2, search.cancel());
        reply.run(page(message(65, false)), null);
        assertEquals(2, sent);
        assertEquals(0, delivered);
    }

    @Test public void newerMediaWalksForwardAndExcludesTheBoundaryMessage() {
        req.offset_id = 100;
        req.add_offset = -40;
        begin(THEM, ME);
        reply.run(page(message(112, false), message(100, true)), null);
        assertEquals(2, sent);
        assertEquals(112, req.offset_id);
        reply.run(page(message(130, true), message(113, false)), null);
        assertEquals(1, result.messages.size());
        assertEquals(130, result.messages.get(0).id);
    }

    @Test public void aRejectedCombinationIsOnlyRetriedOnce() {
        begin(-100, THEM);
        reply.run(null, error(400, "INPUT_FILTER_INVALID"));
        reply.run(null, error(400, "INPUT_FILTER_INVALID"));
        assertEquals(2, sent);
        assertEquals(1, delivered);
        assertEquals("INPUT_FILTER_INVALID", failure.text);
    }

    @Test public void galleryWithoutATotalCanStillLoadEarlierMatches() {
        assertTrue(SharedMediaSender.hasMore(44, false, true));
        assertTrue(SharedMediaSender.hasMore(44, true, false));
        assertFalse(SharedMediaSender.hasMore(44, true, true));
        assertFalse(SharedMediaSender.hasMore(0, false, false));
    }

    @Test public void unfilteredSearchPreservesAllMessagesAndReactions() {
        req.saved_reaction.add(new TLRPC.TL_reactionEmoji());
        begin(THEM, 0);
        reply.run(page(message(35, false), message(33, true)), null);
        assertEquals(1, req.saved_reaction.size());
        assertEquals(2, result.messages.size());
        assertEquals(300, result.count);
    }
}
