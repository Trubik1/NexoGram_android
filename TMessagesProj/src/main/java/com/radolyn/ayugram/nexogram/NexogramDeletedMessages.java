package com.radolyn.ayugram.nexogram;

import org.telegram.messenger.DialogObject;
import org.telegram.messenger.LocaleController;
import org.telegram.messenger.MessageObject;
import org.telegram.messenger.MessagesController;
import org.telegram.messenger.MessagesStorage;
import org.telegram.messenger.R;
import org.telegram.messenger.UserConfig;
import org.telegram.tgnet.SerializedData;
import org.telegram.tgnet.TLRPC;
import org.telegram.tlgen.TLGen_MessageAction_messageActionEmpty;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** Local copies are never inserted into Telegram's messages_v2 or sent back to Telegram. */
public final class NexogramDeletedMessages {
    private NexogramDeletedMessages() {}

    public static boolean allowed(long dialog, TLRPC.Message message, boolean scheduled) {
        if (message == null || message instanceof TLRPC.TL_messageEmpty || message instanceof TLRPC.TL_message_secret
                || message.ttl_period != 0 || message.video_processing_pending || MessageObject.isEphemeral(message)) return false;
        return NexogramHistory.keep(true, message.id, dialog, scheduled, DialogObject.isEncryptedDialog(dialog)
                        || DialogObject.isFolderDialogId(dialog), message.action != null && !(message.action instanceof TLGen_MessageAction_messageActionEmpty),
                message.ttl, message.media == null ? 0 : message.media.ttl_seconds);
    }

    private static String kind(TLRPC.Message msg) {
        if (msg.media == null || msg.media instanceof TLRPC.TL_messageMediaEmpty) return "";
        if (msg.media instanceof TLRPC.TL_messageMediaPhoto) return "photo";
        if (msg.media instanceof TLRPC.TL_messageMediaDocument) {
            TLRPC.Document doc = msg.media.document;
            if (doc != null) {
                if (MessageObject.isRoundVideoDocument(doc)) return "round";
                if (MessageObject.isVoiceDocument(doc)) return "voice";
                if (MessageObject.isGifDocument(doc)) return "gif";
                if (MessageObject.isVideoDocument(doc)) return "video";
            }
            return "document";
        }
        return "other";
    }

    private static byte[] encode(TLRPC.Message msg) {
        SerializedData out = new SerializedData();
        try {
            msg.serializeToStream(out);
            // Bound individual SQLite cursor rows. No media bytes are fetched when taking a snapshot.
            return out.length() <= 256 * 1024 ? out.toByteArray() : null;
        } catch (RuntimeException e) {
            return null;
        } finally {
            out.cleanup();
        }
    }

    private static NexogramArchiveDb.Snapshot snapshot(long owner, long dialog, TLRPC.Message msg) {
        long sender = msg.from_id == null ? 0 : MessageObject.getPeerId(msg.from_id);
        if (sender == 0) sender = msg.out ? owner : dialog;
        return new NexogramArchiveDb.Snapshot(dialog, msg.id, sender, msg.date, msg.message, kind(msg), encode(msg));
    }

    private static boolean persist(long owner, NexogramArchiveDb.Snapshot row) {
        try {
            if (owner <= 0 || !NexogramConfig.isSaveDeletedMessages()) return false;
            NexogramArchiveDb.forOwner(owner).saveDeleted(row);
            return true;
        } catch (RuntimeException e) {
            // A full or damaged archive must not interrupt Telegram's own deletion transaction.
            return false;
        }
    }

    /** Storage queue, before the native row is removed. Do not retain disappearing media. */
    public static boolean capture(long owner, long dialog, int mid, TLRPC.Message msg) {
        if (owner <= 0 || !NexogramConfig.isSaveDeletedMessages() || msg == null || msg.id != mid
                || !allowed(dialog, msg, false)) return false;
        return persist(owner, snapshot(owner, dialog, msg));
    }

    /** Enqueue the read ahead of Telegram's cache update. Ignore updates for which no old text is known. */
    public static void captureEdit(int account, long dialog, int mid, String replacement) {
        long owner = UserConfig.getInstance(account).getClientUserId();
        if (owner <= 0 || !NexogramConfig.isSaveEditedMessages()) return;
        MessagesStorage.getInstance(account).getMessageAsync(dialog, mid, prior -> {
            if (owner != UserConfig.getInstance(account).getClientUserId() || !NexogramConfig.isSaveEditedMessages()) return;
            try {
                if (prior != null && prior.id == mid && allowed(dialog, prior, false)) {
                    NexogramArchiveDb.forOwner(owner).saveEdit(dialog, mid, prior.message, replacement);
                }
            } catch (RuntimeException ignored) {
                // A failed secondary archive write must not block processing Telegram updates.
            }
        });
    }

    /** Some push updates arrive while the visible message is still waiting for its first cache write. */
    public static boolean retainVisible(int account, MessageObject obj) {
        if (obj == null || !NexogramConfig.isSaveDeletedMessages() || obj.isSponsored()
                || !allowed(obj.getDialogId(), obj.messageOwner, obj.scheduled)) return false;
        long owner = UserConfig.getInstance(account).getClientUserId();
        if (owner <= 0) return false;
        if (!obj.nexogramDeleted) {
            NexogramArchiveDb.Snapshot row = snapshot(owner, obj.getDialogId(), obj.messageOwner);
            MessagesStorage.getInstance(account).getStorageQueue().postRunnable(() -> {
                if (owner == UserConfig.getInstance(account).getClientUserId()) persist(owner, row);
            });
        }
        mark(obj);
        return true;
    }

    public static void mark(MessageObject obj) {
        obj.nexogramDeleted = true;
        obj.deleted = false;
        obj.forceUpdate = true;
        obj.setIsRead();
    }

    private static TLRPC.Message decode(long owner, NexogramArchiveDb.Entry row) {
        if (row.payload == null) return null;
        SerializedData data = new SerializedData(row.payload);
        try {
            TLRPC.Message msg = TLRPC.Message.TLdeserialize(data, data.readInt32(true), true);
            if (msg == null || msg.id != row.message || !allowed(row.dialog, msg, false)) return null;
            msg.readAttachPath(data, owner);
            return msg;
        } catch (RuntimeException e) {
            return null;
        } finally {
            data.cleanup();
        }
    }

    private static MessageObject restore(int account, long owner, NexogramArchiveDb.Entry row) {
        if (row.message <= 0 || MessageObject.isEphemeralMessageId(row.message) || row.sent <= 0) return null;
        TLRPC.Message msg = decode(owner, row);
        if (msg == null) {
            MessagesController controller = MessagesController.getInstance(account);
            msg = new TLRPC.TL_message();
            msg.peer_id = controller.getPeer(row.dialog);
            msg.from_id = controller.getPeer(row.sender != 0 ? row.sender : row.dialog);
            msg.flags |= TLRPC.MESSAGE_FLAG_HAS_FROM_ID;
            msg.out = row.sender == owner;
            msg.id = row.message;
            msg.date = row.sent;
            msg.message = row.text;
            if (!row.media.isEmpty()) {
                String label = mediaLabel(row.media);
                msg.message = row.text.isEmpty() ? label : label + "\n" + row.text;
            } else if (row.text.isEmpty()) {
                msg.message = LocaleController.getString(R.string.NexogramArchiveNoText);
            }
        }
        msg.dialog_id = row.dialog;
        msg.unread = msg.media_unread = false;
        msg.send_state = 0;
        msg.grouped_id = 0;
        msg.reply_markup = null;
        msg.reactions = null;
        msg.replies = null;
        msg.views = 0;
        msg.flags &= ~TLRPC.MESSAGE_FLAG_HAS_VIEWS;
        msg.pinned = false;
        MessageObject obj = new MessageObject(account, msg, true, true);
        mark(obj);
        return obj;
    }

    static String mediaLabel(String kind) {
        switch (kind) {
            case "photo": case "image": return LocaleController.getString(R.string.AttachPhoto);
            case "video": return LocaleController.getString(R.string.AttachVideo);
            case "round": case "video_note": return LocaleController.getString(R.string.AttachRound);
            case "voice": case "audio": return LocaleController.getString(R.string.AttachAudio);
            case "gif": return LocaleController.getString(R.string.AttachGif);
            default: return LocaleController.getString(R.string.AttachDocument);
        }
    }

    public static List<MessageObject> readWindow(int account, long dialog, NexogramHistory.Window window, boolean forward) {
        if (window == null || dialog == 0 || DialogObject.isEncryptedDialog(dialog) || DialogObject.isFolderDialogId(dialog)
                || !NexogramConfig.isSaveDeletedMessages()) return Collections.emptyList();
        long owner = UserConfig.getInstance(account).getClientUserId();
        if (owner <= 0) return Collections.emptyList();
        ArrayList<MessageObject> result = new ArrayList<>();
        try {
            for (NexogramArchiveDb.Entry e : NexogramArchiveDb.forOwner(owner).deletedIn(dialog, window, forward)) {
                try {
                    MessageObject obj = restore(account, owner, e);
                    if (obj != null) result.add(obj);
                } catch (RuntimeException ignored) {
                    // Unsupported historical TL layers must not break loading other chat rows.
                }
            }
        } catch (RuntimeException e) {
            return Collections.emptyList();
        }
        if (UserConfig.getInstance(account).getClientUserId() != owner) return Collections.emptyList();
        return result;
    }

    /** A separate notification argument keeps archive objects out of Telegram's cache, replies and unread counters. */
    public static final class Page {
        private final long owner;
        private final long dialog;
        private final List<MessageObject> rows;
        private final boolean forward;

        private Page(long owner, long dialog, List<MessageObject> rows, boolean forward) {
            this.owner = owner;
            this.dialog = dialog;
            this.rows = rows;
            this.forward = forward;
        }

        public boolean contains(int account, long id, int message) {
            if (id != dialog || UserConfig.getInstance(account).getClientUserId() != owner
                    || !NexogramConfig.isSaveDeletedMessages()) return false;
            for (MessageObject row : rows) if (row.getId() == message) return true;
            return false;
        }

        public ArrayList<MessageObject> combine(int account, long id, ArrayList<MessageObject> live) {
            if (id != dialog || UserConfig.getInstance(account).getClientUserId() != owner
                    || !NexogramConfig.isSaveDeletedMessages()) return live;
            return NexogramHistory.merge(live, rows, MessageObject::getId, forward, NexogramDeletedMessages::mark);
        }
    }

    public static Page load(int account, long dialog, List<MessageObject> live, int type,
                            int anchor, int newest, boolean end) {
        if (!NexogramConfig.isSaveDeletedMessages()) return null;
        long owner = UserConfig.getInstance(account).getClientUserId();
        boolean forward = type == MessagesController.LOAD_FORWARD;
        NexogramHistory.Window window = NexogramHistory.window(live, MessageObject::getId, type, anchor, newest, end);
        List<MessageObject> restored = readWindow(account, dialog, window, forward);
        NexogramHistory.Window target = NexogramHistory.missingTarget(restored, MessageObject::getId, type, anchor);
        if (target != null) {
            List<MessageObject> exact = readWindow(account, dialog, target, false);
            if (!exact.isEmpty()) {
                ArrayList<MessageObject> plusTarget = new ArrayList<>(restored);
                plusTarget.addAll(exact);
                restored = plusTarget;
            }
        }
        return restored.isEmpty() ? null : new Page(owner, dialog, restored, forward);
    }
}
