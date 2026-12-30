package com.radolyn.ayugram.nexogram;

import java.sql.*;
import java.util.*;
import java.nio.file.Path;

final class Context {}
final class ApplicationLoader { static final Context applicationContext = new Context(); }
final class UserConfig {
    static UserConfig getInstance(int slot) { return new UserConfig(); }
    long getClientUserId() { return 7; }
}
class ContentValues extends LinkedHashMap<String,Object> {}
abstract class SQLiteOpenHelper {
    private final String file;
    private final int version;
    private SQLiteDatabase db;
    SQLiteOpenHelper(Context context, String name, Object unused, int version) {
        this.file = name;
        this.version = version;
    }
    abstract void onCreate(SQLiteDatabase db);
    abstract void onUpgrade(SQLiteDatabase db, int from, int to);
    SQLiteDatabase getReadableDatabase() { return getWritableDatabase(); }
    SQLiteDatabase getWritableDatabase() {
        if (db == null) {
            db = new SQLiteDatabase(file);
            try (Cursor c = db.rawQuery("PRAGMA user_version", new String[0])) {
                c.moveToFirst();
                int actual = c.getInt(0);
                if (actual == 0) onCreate(db);
                else if (actual < version) onUpgrade(db, actual, version);
            }
            db.execSQL("PRAGMA user_version=" + version);
        }
        return db;
    }
    void close() {
        if (db != null) db.close();
        db = null;
    }
}
final class SQLiteDatabase {
    private final Connection con;
    private boolean success;
    SQLiteDatabase(String name) {
        try {
            Path root = Path.of(System.getProperty("archive.test.dir"));
            con = DriverManager.getConnection("jdbc:sqlite:" + root.resolve(name));
        } catch (SQLException e) { throw new RuntimeException(e); }
    }
    void close() { try { con.close(); } catch (SQLException e) { throw new RuntimeException(e); } }
    void beginTransaction() {
        try { success = false; con.setAutoCommit(false); } catch (SQLException e) { throw new RuntimeException(e); }
    }
    void setTransactionSuccessful() { success = true; }
    void endTransaction() {
        try {
            if (success) con.commit(); else con.rollback();
            con.setAutoCommit(true);
        } catch (SQLException e) { throw new RuntimeException(e); }
    }
    PreparedStatement prepare(String sql, Object[] args) throws SQLException {
        PreparedStatement ps = con.prepareStatement(sql);
        if (args != null) for (int i = 0; i < args.length; i++) ps.setObject(i + 1, args[i]);
        return ps;
    }
    void execSQL(String sql, Object... args) {
        try (PreparedStatement ps = prepare(sql, args)) { ps.executeUpdate(); }
        catch (SQLException e) { throw new RuntimeException(e); }
    }
    Cursor rawQuery(String query, String[] args) {
        try { return new Cursor(prepare(query, args)); }
        catch (SQLException e) { throw new RuntimeException(e); }
    }
    void insertOrThrow(String table, String unused, ContentValues cv) {
        execSQL("INSERT INTO " + table + " (" + String.join(",", cv.keySet()) + ") VALUES ("
                + String.join(",", Collections.nCopies(cv.size(), "?")) + ")", cv.values().toArray());
    }
    void update(String table, ContentValues cv, String where, String[] args) {
        ArrayList<Object> all = new ArrayList<>(cv.values());
        Collections.addAll(all, args);
        execSQL("UPDATE " + table + " SET " + String.join("=?,", cv.keySet()) + "=? WHERE " + where, all.toArray());
    }
    void delete(String table, String where, String[] args) {
        execSQL("DELETE FROM " + table + (where == null ? "" : " WHERE " + where), (Object[]) args);
    }
}
final class Cursor implements AutoCloseable {
    private final PreparedStatement ps;
    private final ResultSet rs;
    Cursor(PreparedStatement ps) throws SQLException { this.ps = ps; rs = ps.executeQuery(); }
    boolean moveToFirst() { return moveToNext(); }
    boolean moveToNext() { try { return rs.next(); } catch (SQLException e) { throw new RuntimeException(e); } }
    long getLong(int i) { try { return rs.getLong(i + 1); } catch (SQLException e) { throw new RuntimeException(e); } }
    int getInt(int i) { return (int)getLong(i); }
    String getString(int i) { try { return rs.getString(i + 1); } catch (SQLException e) { throw new RuntimeException(e); } }
    byte[] getBlob(int i) { try { return rs.getBytes(i + 1); } catch (SQLException e) { throw new RuntimeException(e); } }
    boolean isNull(int i) { try { return rs.getObject(i + 1) == null; } catch (SQLException e) { throw new RuntimeException(e); } }
    @Override public void close() { try { rs.close(); ps.close(); } catch (SQLException e) { throw new RuntimeException(e); } }
}
