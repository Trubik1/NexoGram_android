package org.telegram.messenger;

import org.telegram.tgnet.TLRPC;
import org.telegram.tlgen.TLGen_InputPeer;
import org.telegram.tlgen.TLGen_InputPeer_inputPeerEmpty;
import org.telegram.tlgen.TLMethod_messages_search;

/** Sender of a message in this chat, regardless of the original author of a forward. */
public final class SharedMediaSender {
    private SharedMediaSender() {}

    public static boolean applyTo(TLMethod_messages_search request, long senderId, TLGen_InputPeer peer) {
        if (senderId == 0) {
            return true;
        }
        if (peer == null || peer instanceof TLGen_InputPeer_inputPeerEmpty) {
            return false;
        }
        request.from_id = peer;
        request.flags |= 1;
        return true;
    }

    public static long userId(TLRPC.Message message, long dialogId, long selfId) {
        if (message.from_id != null) {
            return message.from_id.user_id;
        }
        // In one-to-one chats Telegram can encode the sender solely in the out flag.
        return dialogId > 0 ? (message.out ? selfId : dialogId) : 0;
    }

    /** A locally filtered page has no server total. The gallery must still allow paging. */
    public static boolean hasMore(long senderId, boolean dialogDone, boolean migratedDialogDone) {
        return senderId != 0 && (!dialogDone || !migratedDialogDone);
    }

    public static boolean matches(long senderId, TLRPC.Message message, long dialogId, long selfId) {
        return senderId == 0 || senderId == userId(message, dialogId, selfId);
    }
}
