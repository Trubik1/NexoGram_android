package com.radolyn.ayugram.nexogram;

import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteOpenHelper;

import org.telegram.messenger.ApplicationLoader;
import org.telegram.messenger.FileLog;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Локальная SQLite БД для сохранения удалённых сообщений и истории правок (AyuGram Spy).
 */
public final class NexogramArchiveDb extends SQLiteOpenHelper {

    private static volatile NexogramArchiveDb instance;
    private final Set<String> deletedKeys = Collections.synchronizedSet(new HashSet<>());

    public static NexogramArchiveDb getInstance() {
        if (instance == null) {
            synchronized (NexogramArchiveDb.class) {
                if (instance == null) {
                    instance = new NexogramArchiveDb(ApplicationLoader.applicationContext);
                }
            }
        }
        return instance;
    }

    private NexogramArchiveDb(Context context) {
        super(context, "nexogram_archive.db", null, 1);
        loadDeletedKeys();
    }

    private void loadDeletedKeys() {
        try (Cursor c = getReadableDatabase().rawQuery("SELECT dialog_id, msg_id FROM deleted_messages", null)) {
            while (c.moveToNext()) {
                deletedKeys.add(c.getLong(0) + ":" + c.getInt(1));
            }
        } catch (Throwable t) {
            FileLog.e(t);
        }
    }

    public boolean isMessageDeleted(long dialogId, int msgId) {
        return deletedKeys.contains(dialogId + ":" + msgId);
    }

    public void clearDeletedMark(long dialogId, int msgId) {
        deletedKeys.remove(dialogId + ":" + msgId);
        try {
            getWritableDatabase().delete("deleted_messages", "dialog_id = ? AND msg_id = ?", new String[]{String.valueOf(dialogId), String.valueOf(msgId)});
        } catch (Throwable ignored) {
        }
    }

    @Override
    public void onCreate(SQLiteDatabase db) {
        db.execSQL(
                "CREATE TABLE IF NOT EXISTS deleted_messages (" +
                        "id INTEGER PRIMARY KEY AUTOINCREMENT," +
                        "dialog_id INTEGER NOT NULL," +
                        "msg_id INTEGER NOT NULL," +
                        "sender_id INTEGER NOT NULL DEFAULT 0," +
                        "text TEXT NOT NULL DEFAULT ''," +
                        "media_kind TEXT NOT NULL DEFAULT ''," +
                        "msg_date INTEGER NOT NULL DEFAULT 0," +
                        "observed_at INTEGER NOT NULL," +
                        "UNIQUE(dialog_id, msg_id) ON CONFLICT REPLACE)"
        );
        db.execSQL(
                "CREATE TABLE IF NOT EXISTS edited_messages (" +
                        "id INTEGER PRIMARY KEY AUTOINCREMENT," +
                        "dialog_id INTEGER NOT NULL," +
                        "msg_id INTEGER NOT NULL," +
                        "old_text TEXT NOT NULL DEFAULT ''," +
                        "new_text TEXT NOT NULL DEFAULT ''," +
                        "edited_at INTEGER NOT NULL)"
        );
    }

    @Override
    public void onUpgrade(SQLiteDatabase db, int oldVersion, int newVersion) {
    }

    public void saveDeleted(long dialogId, int msgId, long senderId, String text, String mediaKind, int msgDate) {
        if (!NexogramConfig.isSaveDeletedMessages()) {
            return;
        }
        try {
            ContentValues cv = new ContentValues();
            cv.put("dialog_id", dialogId);
            cv.put("msg_id", msgId);
            cv.put("sender_id", senderId);
            cv.put("text", text != null ? text : "");
            cv.put("media_kind", mediaKind != null ? mediaKind : "");
            cv.put("msg_date", msgDate);
            cv.put("observed_at", System.currentTimeMillis() / 1000L);
            getWritableDatabase().insertWithOnConflict("deleted_messages", null, cv, SQLiteDatabase.CONFLICT_REPLACE);
            deletedKeys.add(dialogId + ":" + msgId);
        } catch (Throwable ignored) {
        }
    }

    public void saveEdit(long dialogId, int msgId, String oldText, String newText) {
        if (!NexogramConfig.isSaveEditedMessages()) {
            return;
        }
        try {
            ContentValues cv = new ContentValues();
            cv.put("dialog_id", dialogId);
            cv.put("msg_id", msgId);
            cv.put("old_text", oldText != null ? oldText : "");
            cv.put("new_text", newText != null ? newText : "");
            cv.put("edited_at", System.currentTimeMillis() / 1000L);
            getWritableDatabase().insert("edited_messages", null, cv);
        } catch (Throwable ignored) {
        }
    }

    public List<String> getChatHistorySummary(long dialogId, int limit) {
        List<String> out = new ArrayList<>();
        try (Cursor c = getReadableDatabase().rawQuery(
                "SELECT 'deleted' AS kind, msg_id, text, '' AS new_text, observed_at AS ts FROM deleted_messages WHERE dialog_id = ? " +
                        "UNION ALL " +
                        "SELECT 'edited' AS kind, msg_id, old_text AS text, new_text, edited_at AS ts FROM edited_messages WHERE dialog_id = ? " +
                        "ORDER BY ts DESC LIMIT ?",
                new String[]{String.valueOf(dialogId), String.valueOf(dialogId), String.valueOf(limit)}
        )) {
            java.text.SimpleDateFormat fmt = new java.text.SimpleDateFormat("dd.MM HH:mm", java.util.Locale.getDefault());
            while (c.moveToNext()) {
                String kind = c.getString(0);
                String text = c.getString(2);
                String newText = c.getString(3);
                long ts = c.getLong(4) * 1000L;
                String timeStr = fmt.format(new java.util.Date(ts));
                if ("deleted".equals(kind)) {
                    out.add("[" + timeStr + "] УДАЛЕНО: " + (text.isEmpty() ? "[Медиафайл]" : text));
                } else {
                    out.add("[" + timeStr + "] ИЗМЕНЕНО:\nБыло: " + text + "\nСтало: " + newText);
                }
            }
        } catch (Throwable ignored) {
        }
        return out;
    }

    public int getTotalCount() {
        int total = 0;
        try (Cursor c = getReadableDatabase().rawQuery(
                "SELECT (SELECT COUNT(*) FROM deleted_messages) + (SELECT COUNT(*) FROM edited_messages)",
                null
        )) {
            if (c.moveToFirst()) {
                total = c.getInt(0);
            }
        } catch (Throwable ignored) {
        }
        return total;
    }

    public List<String> getRecentAllSummary(int limit) {
        List<String> out = new ArrayList<>();
        try (Cursor c = getReadableDatabase().rawQuery(
                "SELECT 'deleted' AS kind, dialog_id, text, '' AS new_text, observed_at AS ts FROM deleted_messages " +
                        "UNION ALL " +
                        "SELECT 'edited' AS kind, dialog_id, old_text AS text, new_text, edited_at AS ts FROM edited_messages " +
                        "ORDER BY ts DESC LIMIT ?",
                new String[]{String.valueOf(limit)}
        )) {
            java.text.SimpleDateFormat fmt = new java.text.SimpleDateFormat("dd.MM HH:mm", java.util.Locale.getDefault());
            while (c.moveToNext()) {
                String kind = c.getString(0);
                long dialogId = c.getLong(1);
                String text = c.getString(2);
                String newText = c.getString(3);
                long ts = c.getLong(4) * 1000L;
                String timeStr = fmt.format(new java.util.Date(ts));
                if ("deleted".equals(kind)) {
                    out.add("[" + timeStr + "] (" + dialogId + ") УДАЛЕНО: " + (text.isEmpty() ? "[Медиафайл]" : text));
                } else {
                    out.add("[" + timeStr + "] (" + dialogId + ") ИЗМЕНЕНО:\nБыло: " + text + "\nСтало: " + newText);
                }
            }
        } catch (Throwable ignored) {
        }
        return out;
    }

    public static final class ArchiveEntry {
        public final String kind;
        public final long dialogId;
        public final String timeStr;
        public final String text;
        public final String newText;

        public ArchiveEntry(String kind, long dialogId, String timeStr, String text, String newText) {
            this.kind = kind;
            this.dialogId = dialogId;
            this.timeStr = timeStr;
            this.text = text;
            this.newText = newText;
        }
    }

    public List<ArchiveEntry> getRecentAllEntries(int limit) {
        List<ArchiveEntry> out = new ArrayList<>();
        try (Cursor c = getReadableDatabase().rawQuery(
                "SELECT 'deleted' AS kind, dialog_id, text, '' AS new_text, observed_at AS ts FROM deleted_messages " +
                        "UNION ALL " +
                        "SELECT 'edited' AS kind, dialog_id, old_text AS text, new_text, edited_at AS ts FROM edited_messages " +
                        "ORDER BY ts DESC LIMIT ?",
                new String[]{String.valueOf(limit)}
        )) {
            java.text.SimpleDateFormat fmt = new java.text.SimpleDateFormat("dd.MM HH:mm", java.util.Locale.getDefault());
            while (c.moveToNext()) {
                String kind = c.getString(0);
                long dialogId = c.getLong(1);
                String text = c.getString(2);
                String newText = c.getString(3);
                long ts = c.getLong(4) * 1000L;
                String timeStr = fmt.format(new java.util.Date(ts));
                out.add(new ArchiveEntry(kind, dialogId, timeStr, text != null ? text : "", newText != null ? newText : ""));
            }
        } catch (Throwable t) {
            FileLog.e(t);
        }
        return out;
    }

    public void clearAll() {
        deletedKeys.clear();
        try {
            SQLiteDatabase db = getWritableDatabase();
            db.delete("deleted_messages", null, null);
            db.delete("edited_messages", null, null);
        } catch (Throwable t) {
            FileLog.e(t);
        }
    }
}
