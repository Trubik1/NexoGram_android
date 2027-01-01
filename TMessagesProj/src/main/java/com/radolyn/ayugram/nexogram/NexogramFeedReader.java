package com.radolyn.ayugram.nexogram;

import android.text.TextUtils;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.telegram.SQLite.SQLiteCursor;
import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.ChatObject;
import org.telegram.messenger.FileLog;
import org.telegram.messenger.MessagesController;
import org.telegram.messenger.MessagesStorage;
import org.telegram.tgnet.NativeByteBuffer;
import org.telegram.tgnet.TLRPC;
import org.telegram.tlgen.TLGen_Chat;
import org.telegram.tlgen.TLGen_Dialog;
import org.telegram.tlgen.TLGen_MessageFwdHeader;

import static com.radolyn.ayugram.nexogram.NexogramFeedDigestMath.Post;

/** Read the newest channel rows in small batches, yielding to other storage tasks. */
final class NexogramFeedReader {
    private static final int LIMIT = 2000, BATCH = 64;
    private final Map<Long, String> channels = new HashMap<>();
    private final Set<Long> protectedChannels = new HashSet<>();
    private final List<Post> posts = new ArrayList<>();
    private final long[] rows = new long[LIMIT];
    private final MessagesStorage storage;
    private final int now;
    private final Callback callback;
    private int count;
    private volatile boolean cancelled;

    interface Callback {
        void finished(List<Post> posts, boolean atLimit);
    }

    NexogramFeedReader(MessagesController controller, MessagesStorage storage, int now, Callback callback) {
        this.storage = storage;
        this.now = now;
        this.callback = callback;
        for (TLGen_Dialog dialog : controller.getAllDialogs()) {
            if (dialog.id >= 0) continue;
            TLGen_Chat chat = controller.getChat(-dialog.id);
            if (!subscribed(chat)) continue;
            channels.put(chat.id, chat.title);
            if (controller.isChatNoForwards(chat)) protectedChannels.add(chat.id);
        }
    }

    static boolean subscribed(TLGen_Chat chat) {
        return chat != null && chat.broadcast && ChatObject.isChannelAndNotMegaGroup(chat)
                && !ChatObject.isNotInChat(chat) && !ChatObject.isMonoForum(chat);
    }

    void cancel() {
        cancelled = true;
    }

    void start() {
        storage.getStorageQueue().postRunnable(() -> {
            if (cancelled) return;
            if (channels.isEmpty()) {
                finish(posts);
                return;
            }
            // Only the indexed columns participate in sorting. Read the message blobs later.
            StringBuilder ids = new StringBuilder();
            for (long channel : channels.keySet()) {
                if (ids.length() > 0) ids.append(',');
                ids.append(-channel);
            }
            try {
                SQLiteCursor cursor = storage.getDatabase().queryFinalized(
                        "SELECT rowid FROM messages_v2 WHERE uid IN (" + ids + ") AND date BETWEEN ? AND ? "
                        + "AND mid>0 ORDER BY date DESC,mid DESC,uid ASC LIMIT " + LIMIT, now - 7 * 86400, now);
                try {
                    while (!cancelled && cursor.next()) rows[count++] = cursor.longValue(0);
                } finally {
                    cursor.dispose();
                }
            } catch (Exception e) {
                FileLog.e(e);
                finish(null);
                return;
            }
            read(0);
        });
    }

    private void read(int from) {
        if (cancelled) return;
        if (from >= count) {
            finish(posts);
            return;
        }
        int end = Math.min(from + BATCH, count);
        StringBuilder ids = new StringBuilder();
        for (int i = from; i < end; i++) {
            if (i > from) ids.append(',');
            ids.append(rows[i]);
        }
        try {
            SQLiteCursor cursor = storage.getDatabase().queryFinalized(
                    "SELECT mid,date,data,uid FROM messages_v2 WHERE rowid IN (" + ids + ") AND mid>0 AND date BETWEEN ? AND ?",
                    now - 7 * 86400, now);
            try {
                while (!cancelled && cursor.next()) {
                    long channel = -cursor.longValue(3);
                    // Re-check membership: a row could have been replaced between batches.
                    if (!channels.containsKey(channel)) continue;
                    NativeByteBuffer data = cursor.byteBufferValue(2);
                    if (data == null) continue;
                    try {
                        TLRPC.Message message = TLRPC.Message.TLdeserialize(data, data.readInt32(true), false);
                        if (message == null || message.action != null || TextUtils.isEmpty(message.message)) continue;
                        add(channel, cursor.intValue(0), cursor.intValue(1), message);
                    } catch (RuntimeException malformedRow) {
                        FileLog.e(malformedRow);
                    } finally {
                        data.reuse();
                    }
                }
            } finally {
                cursor.dispose();
            }
        } catch (Exception error) {
            FileLog.e(error);
            finish(null);
            return;
        }
        if (!cancelled) storage.getStorageQueue().postRunnable(() -> read(end));
    }

    private void add(long channel, int id, int date, TLRPC.Message message) {
        String origin = channel + ":" + id;
        TLGen_MessageFwdHeader fwd = message.fwd_from;
        if (fwd != null && fwd.channel_post > 0 && fwd.from_id != null && fwd.from_id.channel_id != 0) {
            origin = fwd.from_id.channel_id + ":" + fwd.channel_post;
        }
        StringBuilder links = new StringBuilder();
        for (TLRPC.MessageEntity entity : message.entities) {
            if (entity.url != null) links.append(entity.url).append(' ');
        }
        posts.add(new Post(channel, id, date, channels.get(channel), message.message, origin,
                links.toString(), message.noforwards || protectedChannels.contains(channel)));
    }

    private void finish(List<Post> result) {
        AndroidUtilities.runOnUIThread(() -> {
            if (!cancelled) callback.finished(result, count == LIMIT);
        });
    }
}
