package org.telegram.messenger;

import org.junit.Test;
import org.telegram.tgnet.TLRPC;

import static org.junit.Assert.*;

public class SharedMediaSenderTest {
    private static final long ME = 5_000_000_001L;
    private static final long MEMBER = 9_294_967_297L;
    private static final long GROUP = -101L;

    private static TLRPC.TL_message message(long from) {
        TLRPC.TL_message message = new TLRPC.TL_message();
        if (from != 0) {
            message.from_id = new TLRPC.TL_peerUser();
            message.from_id.user_id = from;
        }
        return message;
    }

    @Test public void searchCombinesMemberTopicMediaQueryAndPage() {
        TLRPC.TL_messages_search request = new TLRPC.TL_messages_search();
        request.flags = 2;
        request.top_msg_id = 52;
        request.q = "report";
        request.offset_id = 1405;
        request.filter = new TLRPC.TL_inputMessagesFilterDocument();
        TLRPC.TL_inputPeerUser user = new TLRPC.TL_inputPeerUser();
        user.user_id = MEMBER;
        assertTrue(SharedMediaSender.applyTo(request, MEMBER, user));
        assertEquals(3, request.flags);
        assertSame(user, request.from_id);
        assertEquals(52, request.top_msg_id);
        assertEquals(1405, request.offset_id);
        assertEquals("report", request.q);
        assertTrue(request.filter instanceof TLRPC.TL_inputMessagesFilterDocument);
    }

    @Test public void missingPeerCannotSilentlySearchAllMembers() {
        TLRPC.TL_messages_search request = new TLRPC.TL_messages_search();
        assertFalse(SharedMediaSender.applyTo(request, MEMBER, null));
        assertFalse(SharedMediaSender.applyTo(request, MEMBER, new TLRPC.TL_inputPeerEmpty()));
        assertNull(request.from_id);
        assertEquals(0, request.flags);
        assertTrue(SharedMediaSender.applyTo(request, ME, new TLRPC.TL_inputPeerSelf()));
        assertEquals(1, request.flags);
    }

    @Test public void clearLeavesNormalSearchUntouched() {
        TLRPC.TL_messages_search request = new TLRPC.TL_messages_search();
        request.flags = 8;
        assertTrue(SharedMediaSender.applyTo(request, 0, null));
        assertNull(request.from_id);
        assertEquals(8, request.flags);
        assertTrue(SharedMediaSender.matches(0, message(0), GROUP, ME));
    }

    @Test public void forwardedMediaBelongsToThePersonWhoSentItHere() {
        TLRPC.TL_message forwarded = message(MEMBER);
        forwarded.fwd_from = new TLRPC.TL_messageFwdHeader();
        forwarded.fwd_from.from_id = message(ME).from_id;
        assertTrue(SharedMediaSender.matches(MEMBER, forwarded, GROUP, ME));
        assertFalse(SharedMediaSender.matches(ME, forwarded, GROUP, ME));
        assertFalse(SharedMediaSender.matches((int) MEMBER, forwarded, GROUP, ME));
    }

    @Test public void privateChatsMayOmitTheSender() {
        TLRPC.TL_message photo = message(0);
        assertTrue(SharedMediaSender.matches(MEMBER, photo, MEMBER, ME));
        assertFalse(SharedMediaSender.matches(ME, photo, MEMBER, ME));
        photo.out = true;
        assertTrue(SharedMediaSender.matches(ME, photo, MEMBER, ME));
        assertFalse(SharedMediaSender.matches(MEMBER, photo, MEMBER, ME));
    }

    @Test public void anonymousOrChannelAuthorsAreNotMembers() {
        TLRPC.TL_message post = message(0);
        post.out = true;
        assertFalse(SharedMediaSender.matches(ME, post, GROUP, ME));
        post.from_id = new TLRPC.TL_peerChannel();
        post.from_id.channel_id = MEMBER;
        assertFalse(SharedMediaSender.matches(MEMBER, post, GROUP, ME));
        assertFalse(SharedMediaSender.matches(ME, post, GROUP, ME));
    }
}
