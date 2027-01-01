package com.radolyn.ayugram.nexogram;

import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteOpenHelper;

import org.telegram.messenger.ApplicationLoader;
import org.telegram.messenger.UserConfig;

import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.BooleanSupplier;

/** One archive per Telegram identity, independent of the reusable Android account slot. */
public final class NexogramArchiveDb extends SQLiteOpenHelper {
    private static final Map<Long, NexogramArchiveDb> INSTANCES = new HashMap<>();
    private final long owner;
    private volatile long generation;

    public static synchronized NexogramArchiveDb forOwner(long owner) {
        if (owner < 0) throw new IllegalArgumentException();
        NexogramArchiveDb value = INSTANCES.get(owner);
        if (value == null) {
            value = new NexogramArchiveDb(ApplicationLoader.applicationContext, owner);
            INSTANCES.put(owner, value);
        }
        return value;
    }

    public static NexogramArchiveDb forAccount(int account) {
        long owner = UserConfig.getInstance(account).getClientUserId();
        if (owner <= 0) throw new IllegalStateException("Inactive account");
        return forOwner(owner);
    }

    // Only the explicit unassigned section may display the old shared database.
    NexogramArchiveDb(Context context, long owner) {
        super(context, owner == 0 ? "nexogram_archive.db" : "nexogram_archive_" + owner + ".db", null, 2);
        this.owner = owner;
    }

    @Override
    public void onCreate(SQLiteDatabase db) {
        db.execSQL("CREATE TABLE deleted_messages (" +
                "id INTEGER PRIMARY KEY AUTOINCREMENT, dialog_id INTEGER NOT NULL, msg_id INTEGER NOT NULL," +
                "sender_id INTEGER NOT NULL DEFAULT 0, text TEXT NOT NULL DEFAULT '', media_kind TEXT NOT NULL DEFAULT ''," +
                "msg_date INTEGER NOT NULL DEFAULT 0, observed_at INTEGER NOT NULL, UNIQUE(dialog_id,msg_id))");
        db.execSQL("CREATE TABLE edited_messages (" +
                "id INTEGER PRIMARY KEY AUTOINCREMENT, dialog_id INTEGER NOT NULL, msg_id INTEGER NOT NULL," +
                "old_text TEXT NOT NULL DEFAULT '', new_text TEXT NOT NULL DEFAULT '', edited_at INTEGER NOT NULL)");
        onUpgrade(db, 1, 2);
    }

    @Override
    public void onUpgrade(SQLiteDatabase db, int from, int to) {
        if (from < 2) {
            db.execSQL("ALTER TABLE deleted_messages ADD COLUMN payload BLOB");
            db.execSQL("ALTER TABLE deleted_messages ADD COLUMN origin TEXT");
            db.execSQL("ALTER TABLE deleted_messages ADD COLUMN remote_seq INTEGER");
            db.execSQL("ALTER TABLE deleted_messages ADD COLUMN file_name TEXT NOT NULL DEFAULT ''");
            db.execSQL("ALTER TABLE deleted_messages ADD COLUMN vault_chat_id INTEGER NOT NULL DEFAULT 0");
            db.execSQL("ALTER TABLE deleted_messages ADD COLUMN vault_message_id INTEGER NOT NULL DEFAULT 0");
            db.execSQL("ALTER TABLE edited_messages ADD COLUMN origin TEXT");
            db.execSQL("ALTER TABLE edited_messages ADD COLUMN remote_seq INTEGER");
            db.execSQL("ALTER TABLE edited_messages ADD COLUMN sender_id INTEGER NOT NULL DEFAULT 0");
            addSearchColumn(db, "deleted_messages", "text");
            addSearchColumn(db, "edited_messages", "old_text || char(10) || new_text");
            db.execSQL("CREATE UNIQUE INDEX edited_remote ON edited_messages(origin,remote_seq)");
            db.execSQL("CREATE INDEX edits_by_id ON edited_messages(dialog_id,msg_id,edited_at)");
            db.execSQL("CREATE INDEX edits_recent ON edited_messages(edited_at DESC,id DESC)");
            db.execSQL("CREATE INDEX deleted_recent ON deleted_messages(observed_at DESC,id DESC)");
            db.execSQL("CREATE TABLE sync_state(source TEXT PRIMARY KEY, server TEXT NOT NULL, seq INTEGER NOT NULL, updated_at INTEGER NOT NULL)");
            db.execSQL("CREATE TABLE sync_floor(server TEXT PRIMARY KEY, seq INTEGER NOT NULL)");
            db.execSQL("CREATE TABLE removed(dialog_id INTEGER NOT NULL, msg_id INTEGER NOT NULL, PRIMARY KEY(dialog_id,msg_id))");
        }
    }

    // SQLite's built-in lower() only folds ASCII. Normalize once on write, including a v1 upgrade.
    private static void addSearchColumn(SQLiteDatabase db, String table, String expression) {
        db.execSQL("ALTER TABLE " + table + " ADD COLUMN search_text TEXT NOT NULL DEFAULT ''");
        long last = 0;
        while (true) {
            Map<Long, String> page = new HashMap<>();
            try (Cursor c = db.rawQuery("SELECT id," + expression + " FROM " + table + " WHERE id>? ORDER BY id LIMIT 100",
                    new String[]{Long.toString(last)})) {
                while (c.moveToNext()) {
                    last = c.getLong(0);
                    page.put(last, NexogramHistory.searchable(c.getString(1)));
                }
            }
            if (page.isEmpty()) break;
            for (Map.Entry<Long, String> item : page.entrySet()) {
                db.execSQL("UPDATE " + table + " SET search_text=? WHERE id=?", new Object[]{item.getValue(), item.getKey()});
            }
        }
    }

    static final class Snapshot {
        final long dialog, sender;
        final int message, sent;
        final String text, media;
        final byte[] payload;

        Snapshot(long dialog, int message, long sender, int sent, String text, String media, byte[] payload) {
            this.dialog = dialog;
            this.message = message;
            this.sender = sender;
            this.sent = sent;
            this.text = text == null ? "" : text;
            this.media = media == null ? "" : media;
            this.payload = payload;
        }
    }

    private static long one(SQLiteDatabase db, String sql, String... args) {
        try (Cursor cursor = db.rawQuery(sql, args)) {
            return cursor.moveToFirst() ? cursor.getLong(0) : 0L;
        }
    }

    private static int now() {
        return (int) (System.currentTimeMillis() / 1000L);
    }

    private static String[] keys(long dialog, int msg) {
        return new String[]{Long.toString(dialog), Integer.toString(msg)};
    }

    private static final String KEY = "dialog_id=? AND msg_id=?";

    void saveDeleted(Snapshot row) {
        if (owner == 0 || row == null || row.dialog == 0 || row.message <= 0) return;
        SQLiteDatabase db = getWritableDatabase();
        db.beginTransaction();
        try {
            putDeleted(db, row, null, null);
            db.setTransactionSuccessful();
        } finally {
            db.endTransaction();
        }
    }

    /** Fill in missing fields independently. A later text-only response must never replace a TL snapshot. */
    private static boolean putDeleted(SQLiteDatabase db, Snapshot row, String origin, NexogramArchiveSync.Event event) {
        String[] ids = keys(row.dialog, row.message);
        if (one(db, "SELECT 1 FROM removed WHERE " + KEY, ids) != 0) return false;
        ContentValues v = new ContentValues();
        boolean found;
        try (Cursor c = db.rawQuery("SELECT sender_id,text,media_kind,msg_date,payload IS NOT NULL,origin,remote_seq " +
                "FROM deleted_messages WHERE " + KEY, ids)) {
            found = c.moveToFirst();
            if (!found) {
                v.put("dialog_id", row.dialog);
                v.put("msg_id", row.message);
                v.put("observed_at", event == null ? now() : event.observed);
            }
            if (row.sender != 0 && (!found || c.getLong(0) == 0)) v.put("sender_id", row.sender);
            if (!row.text.isEmpty() && (!found || c.getString(1).isEmpty())) {
                v.put("text", row.text);
                v.put("search_text", NexogramHistory.searchable(row.text));
            }
            if (!row.media.isEmpty() && (!found || c.getString(2).isEmpty() || "other".equals(c.getString(2)))) {
                v.put("media_kind", row.media);
            }
            if (row.sent > 0 && (!found || c.getInt(3) == 0)) v.put("msg_date", row.sent);
            if (row.payload != null && (!found || c.getInt(4) == 0)) v.put("payload", row.payload);
            if (event != null && (!found || c.isNull(5) || (origin.equals(c.getString(5)) && c.getLong(6) < event.sequence))) {
                v.put("origin", origin);
                v.put("remote_seq", event.sequence);
                v.put("observed_at", event.observed);
                if (!event.fileName.isEmpty()) v.put("file_name", event.fileName);
                if (event.vaultMessage != 0) {
                    v.put("vault_chat_id", event.vaultDialog);
                    v.put("vault_message_id", event.vaultMessage);
                }
            }
        }
        if (!found) {
            db.insertOrThrow("deleted_messages", null, v);
        } else if (v.size() != 0) {
            db.update("deleted_messages", v, KEY, ids);
        }
        return !found || v.size() != 0;
    }

    public void saveEdit(long dialog, int msg, String before, String after) {
        if (owner == 0 || dialog == 0 || msg <= 0 || !NexogramHistory.changed(before, after)) return;
        SQLiteDatabase db = getWritableDatabase();
        db.beginTransaction();
        try {
            putEdit(db, dialog, msg, before, after, null, null);
            db.setTransactionSuccessful();
        } finally {
            db.endTransaction();
        }
    }

    private static boolean putEdit(SQLiteDatabase db, long dialog, int msg, String before, String after,
                                   String origin, NexogramArchiveSync.Event event) {
        before = before == null ? "" : before;
        after = after == null ? "" : after;
        if (!NexogramHistory.changed(before, after)) return false;
        if (event != null && one(db, "SELECT 1 FROM edited_messages WHERE origin=? AND remote_seq=?",
                origin, Long.toString(event.sequence)) != 0) return false;
        int time = event == null ? now() : event.observed;
        // Match a local echo only once, so A -> B -> A -> B keeps both A -> B transitions.
        long id = one(db, "SELECT id FROM edited_messages WHERE " + KEY + " AND old_text=? AND new_text=?" +
                        (event == null ? " AND origin IS NOT NULL" : " AND origin IS NULL") +
                        " AND abs(edited_at-?)<=120 ORDER BY id DESC LIMIT 1",
                Long.toString(dialog), Integer.toString(msg), before, after, Integer.toString(time));
        ContentValues v = new ContentValues();
        if (event != null) {
            v.put("origin", origin);
            v.put("remote_seq", event.sequence);
            v.put("sender_id", event.sender);
        }
        v.put("edited_at", time);
        if (id > 0) {
            if (event != null) db.update("edited_messages", v, "id=?", new String[]{Long.toString(id)});
            return false;
        }
        v.put("dialog_id", dialog);
        v.put("msg_id", msg);
        v.put("old_text", before);
        v.put("new_text", after);
        v.put("search_text", NexogramHistory.searchable(before + "\n" + after));
        db.insertOrThrow("edited_messages", null, v);
        return true;
    }

    private static long cursor(SQLiteDatabase db, String key, String server) {
        return Math.max(one(db, "SELECT seq FROM sync_state WHERE source=?", key),
                one(db, "SELECT seq FROM sync_floor WHERE server=?", server));
    }

    /** Invalidate pending batches when the user explicitly clears this archive. */
    NexogramArchiveSync.Store store(String server, boolean deletes, boolean edits, BooleanSupplier valid) {
        String key = NexogramHistory.source(server, deletes, edits);
        long version = generation;
        return new NexogramArchiveSync.Store() {
            @Override
            public long cursor() {
                return NexogramArchiveDb.cursor(getReadableDatabase(), key, server);
            }

            @Override
            public int commit(long since, NexogramArchiveSync.Page page) throws IOException {
                SQLiteDatabase db = getWritableDatabase();
                db.beginTransaction();
                try {
                    if (page.owner != owner || version != generation || !valid.getAsBoolean()
                            || NexogramArchiveDb.cursor(db, key, server) != since) {
                        throw new IOException("Stale archive page");
                    }
                    int changes = 0;
                    for (NexogramArchiveSync.Event e : page.events) {
                        if (e.deleted && deletes) {
                            Snapshot row = new Snapshot(e.dialog, e.message, e.sender, e.sent, e.text, e.mediaKind, null);
                            if (putDeleted(db, row, server, e)) changes++;
                        } else if (!e.deleted && edits && putEdit(db, e.dialog, e.message, e.text, e.replacement, server, e)) {
                            changes++;
                        }
                    }
                    if (!valid.getAsBoolean()) throw new IOException("Account changed");
                    db.execSQL("INSERT OR REPLACE INTO sync_state(source,server,seq,updated_at) VALUES (?,?,?,?)",
                            new Object[]{key, server, page.next, now()});
                    db.setTransactionSuccessful();
                    return changes;
                } finally {
                    db.endTransaction();
                }
            }
        };
    }

    long lastSync(String server) {
        return one(getReadableDatabase(), "SELECT MAX(updated_at) FROM sync_state WHERE server=?", server);
    }

    public int getTotalCount() {
        return (int) one(getReadableDatabase(), "SELECT (SELECT COUNT(*) FROM deleted_messages) + (SELECT COUNT(*) FROM edited_messages)");
    }

    static final class Entry {
        final boolean deleted;
        final long dialog, sender, vaultDialog;
        final int message, sent, observed, vaultMessage;
        final String text, replacement, media, origin, fileName;
        final byte[] payload;

        Entry(Cursor c) {
            deleted = c.getInt(0) == 1;
            dialog = c.getLong(1);
            message = c.getInt(2);
            sender = c.getLong(3);
            sent = c.getInt(4);
            observed = c.getInt(5);
            text = c.getString(6);
            replacement = c.getString(7);
            media = c.getString(8);
            origin = c.getString(9);
            fileName = c.getString(10);
            vaultDialog = c.getLong(11);
            vaultMessage = c.getInt(12);
            payload = c.isNull(13) ? null : c.getBlob(13);
        }
    }

    private static final String DELETED = "SELECT 1 AS deleted,dialog_id,msg_id,sender_id,msg_date,observed_at AS stamp," +
            "text,'' AS replacement,media_kind,origin,file_name,vault_chat_id,vault_message_id,";
    private static final String EDITED = "SELECT 0 AS deleted,dialog_id,msg_id,sender_id,0 AS msg_date,edited_at AS stamp," +
            "old_text AS text,new_text AS replacement,'' AS media_kind,origin,'' AS file_name,0,0,NULL,id FROM edited_messages";

    enum Filter { ALL, DELETED, EDITED }

    List<Entry> recent(long dialog, Filter filter, int limit, int offset) {
        return recent(dialog, filter, limit, offset, "");
    }

    List<Entry> recent(long dialog, Filter filter, int limit, int offset, String query) {
        ArrayList<String> parameters = new ArrayList<>();
        String clause = "";
        if (dialog != 0) {
            clause = " WHERE dialog_id=?";
            parameters.add(Long.toString(dialog));
        }
        String term = NexogramHistory.searchable(query).trim();
        if (!term.isEmpty()) {
            clause += (clause.isEmpty() ? " WHERE " : " AND ") + "instr(search_text,?) > 0";
            parameters.add(term);
        }
        String deleted = DELETED + "NULL,id FROM deleted_messages" + clause;
        String edited = EDITED + clause;
        String sql = filter == Filter.DELETED ? deleted : filter == Filter.EDITED ? edited : deleted + " UNION ALL " + edited;
        if (filter == Filter.ALL) parameters.addAll(new ArrayList<>(parameters));
        String[] args = parameters.toArray(new String[0]);
        return rows(sql + " ORDER BY stamp DESC,deleted DESC,id DESC LIMIT " + Math.max(1, Math.min(101, limit))
                + " OFFSET " + Math.max(0, offset), args);
    }

    List<Entry> deletedIn(long dialog, NexogramHistory.Window window, boolean ascending) {
        if (owner == 0 || dialog == 0 || window == null) return new ArrayList<>();
        return rows(DELETED + "payload,id FROM deleted_messages WHERE dialog_id=? AND msg_id BETWEEN ? AND ?" +
                        " ORDER BY msg_id " + (ascending ? "ASC" : "DESC") + " LIMIT 100",
                new String[]{Long.toString(dialog), Integer.toString(window.first), Integer.toString(window.last)});
    }

    Entry find(long dialog, int message) {
        List<Entry> result = rows(DELETED + "NULL,id FROM deleted_messages WHERE " + KEY, keys(dialog, message));
        return result.isEmpty() ? null : result.get(0);
    }

    private List<Entry> rows(String sql, String[] selection) {
        List<Entry> entries = new ArrayList<>();
        try (Cursor cursor = getReadableDatabase().rawQuery(sql, selection)) {
            while (cursor.moveToNext()) entries.add(new Entry(cursor));
        }
        return entries;
    }

    void remove(long dialog, int message) {
        SQLiteDatabase db = getWritableDatabase();
        db.beginTransaction();
        try {
            db.execSQL("INSERT OR IGNORE INTO removed(dialog_id,msg_id) VALUES(?,?)", new Object[]{dialog, message});
            db.delete("deleted_messages", KEY, keys(dialog, message));
            db.setTransactionSuccessful();
        } finally {
            db.endTransaction();
        }
    }

    /** Clear this phone only. Keep the high-water mark, including across changes to the enabled filters. */
    public void clearAll() {
        SQLiteDatabase db = getWritableDatabase();
        db.beginTransaction();
        try {
            generation++;
            db.execSQL("INSERT OR REPLACE INTO sync_floor(server,seq) SELECT server,MAX(seq) FROM sync_state GROUP BY server");
            db.delete("deleted_messages", null, null);
            db.delete("edited_messages", null, null);
            db.delete("removed", null, null);
            db.setTransactionSuccessful();
        } finally {
            db.endTransaction();
        }
    }
}
