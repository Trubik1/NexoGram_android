package com.radolyn.ayugram.nexogram;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import java.io.IOException;
import java.util.List;
import static org.junit.Assert.*;
import static com.radolyn.ayugram.nexogram.NexogramArchiveDb.*;
import static com.radolyn.ayugram.nexogram.NexogramArchiveSync.*;

public class ArchiveDatabaseTest {
    private static int uid = 71;
    private NexogramArchiveDb db;
    private long owner;
    private static final String url = "https://archive.invalid";
    private Store store() { return db.store(url, true, true, () -> true); }

    @Before public void setup() {
        owner = uid++;
        db = new NexogramArchiveDb(null, owner);
    }

    @After public void close() {
        db.close();
    }

    private static String event(int seq, long chat, int id, boolean deleted) {
        return "{\"seq\":" + seq + ",\"chat_id\":" + chat + ",\"message_id\":" + id
                + ",\"sender_id\":9007199254740993,\"kind\":\"" + (deleted ? "deleted" : "edited")
                + "\",\"text\":\"first\",\"new_text\":\"second\",\"message_date\":\"2026-01-01T04:30:00+04:30\","
                + "\"observed_at\":\"2026-01-01T00:01:00Z\",\"vault_media\":{\"media_kind\":\"voice\","
                + "\"vault_chat_id\":1234,\"vault_message_id\":8}}";
    }

    private Page page(int next, String... events) throws IOException {
        return parse("{\"owner_user_id\":" + owner + ",\"events\":[" + String.join(",",events)
                + "],\"next_seq\":" + next + ",\"has_more\":false}", owner, 0);
    }

    @Test public void actualDatabaseReopensWithTheCursorAndRichSnapshot() throws Exception {
        db.saveDeleted(new Snapshot(-30, 2, 0, 0, "original caption", "", new byte[]{1,2,3}));
        store().commit(0, page(7, event(7,-30,2,true)));
        db.close();
        db = new NexogramArchiveDb(null, owner);
        assertEquals(7, store().cursor());
        assertEquals(1, db.getTotalCount());
        Entry e = db.deletedIn(-30, NexogramHistory.window(List.of(1,3), i -> i, 3, 0, 0, false), false).get(0);
        assertEquals("original caption", e.text);
        assertEquals("voice", e.media);
        assertEquals(9007199254740993L, e.sender);
        assertArrayEquals(new byte[]{1,2,3}, e.payload);
        assertEquals(8, e.vaultMessage);
        assertEquals(1234, e.vaultDialog);
        assertEquals(1767225660, e.observed);
        assertTrue(db.lastSync(url)>0);
    }

    @Test public void isolatedOwnersAndDifferentDialogsMayUseTheSameId() throws Exception {
        store().commit(0, page(8, event(4,30,2,true), event(7,-30,2,true), event(8,-30,2,false)));
        assertEquals(3,db.getTotalCount());
        assertEquals(2,db.recent(-30,Filter.ALL,40,0).size());
        assertEquals(1,db.recent(-30,Filter.EDITED,40,0).size());
        assertEquals(2,db.recent(0,Filter.DELETED,40,0).size());
        assertEquals(1,db.recent(0,Filter.ALL,2,2).size());
        NexogramArchiveDb other = new NexogramArchiveDb(null, uid++);
        assertEquals(0,other.getTotalCount());
        assertThrows(IOException.class, () -> other.store(url,true,true,()->true)
                .commit(0,page(1,event(1,30,2,true))));
        assertEquals(0,other.getTotalCount());
        other.close();
    }

    @Test public void sqliteErrorOnSecondRowRollsBackFirstRowAndCursor() throws Exception {
        db.getWritableDatabase().execSQL("CREATE TRIGGER fail_second BEFORE INSERT ON deleted_messages WHEN NEW.msg_id=2 BEGIN SELECT RAISE(ABORT,'test'); END");
        Page batch = page(8,event(7,30,1,true),event(8,30,2,true));
        assertThrows(RuntimeException.class, () -> store().commit(0,batch));
        assertEquals(0,db.getTotalCount());
        assertEquals(0,store().cursor());
        db.getWritableDatabase().execSQL("DROP TRIGGER fail_second");
        assertEquals(2,store().commit(0,batch));
        assertEquals(8,store().cursor());
        assertThrows(IOException.class, () -> store().commit(0,batch));
        assertEquals(2,db.getTotalCount());
    }

    @Test public void filteringThenEnablingBothDoesNotRepeatEditsOrResurrectClearedRows() throws Exception {
        Page batch = page(8,event(7,30,1,true),event(8,30,2,false));
        db.store(url,false,true,()->true).commit(0,batch);
        assertEquals(1,db.getTotalCount());
        store().commit(0,batch);
        assertEquals(2,db.getTotalCount());
        Store pending = store();
        db.clearAll();
        assertThrows(IOException.class, () -> pending.commit(8,page(9,event(9,30,3,true))));
        assertEquals(8,db.store(url,true,false,()->true).cursor());
        assertEquals(0,db.getTotalCount());
        assertEquals(0,db.store("https://another.invalid",true,true,()->true).cursor());
        store().commit(8,page(9,event(9,30,3,true)));
        assertEquals(1,db.getTotalCount());
    }

    @Test public void literalCyrillicSearchMatchesTextAndBothSidesOfEdits() {
        db.saveDeleted(new Snapshot(-30,2,1,1,"Ёжик 100%","",null));
        db.saveEdit(-30,3,"Вчера","ЕЖИК пришёл");
        db.saveEdit(30,3,"ВЧЕРА","завтра");
        assertEquals(2, db.recent(-30,Filter.ALL,10,0,"ежик").size());
        assertEquals(1, db.recent(0,Filter.ALL,10,0,"%").size());
        assertEquals(2, db.recent(0,Filter.EDITED,10,0,"вчера").size());
        assertEquals(1, db.recent(-30,Filter.EDITED,10,0,"ПРИШЕЛ").size());
        assertEquals(0, db.recent(0,Filter.ALL,10,0,"' OR 1=1 --").size());
        assertEquals("Ёжик 100%", db.find(-30,2).text);
        assertNull(db.find(30,2));
    }

    @Test public void removedRowStaysHiddenAfterDelayedCloudEcho() throws Exception {
        db.saveDeleted(new Snapshot(-30,2,1,1,"gone","",null));
        db.remove(-30,2);
        store().commit(0,page(9,event(9,-30,2,true)));
        assertEquals(0,db.getTotalCount());
        assertEquals(9,store().cursor());
    }

    @Test public void changingAccountDuringCommitRejectsEntirePage() throws Exception {
        int[] checks = {0};
        Store changing = db.store(url,true,true,()->++checks[0] == 1);
        assertThrows(IOException.class,() -> changing.commit(0,page(1,event(1,30,9,true))));
        assertEquals(0,db.getTotalCount());
        assertEquals(0,store().cursor());
    }

    @Test public void v1UpgradePreservesUnassignedRowsWithoutInjectingThemIntoChats() {
        SQLiteDatabase v1 = new SQLiteDatabase("nexogram_archive.db");
        v1.execSQL("CREATE TABLE deleted_messages(id INTEGER PRIMARY KEY,dialog_id INTEGER,msg_id INTEGER,sender_id INTEGER,text TEXT,media_kind TEXT,msg_date INTEGER,observed_at INTEGER,UNIQUE(dialog_id,msg_id) ON CONFLICT REPLACE)");
        v1.execSQL("CREATE TABLE edited_messages(id INTEGER PRIMARY KEY,dialog_id INTEGER,msg_id INTEGER,old_text TEXT,new_text TEXT,edited_at INTEGER)");
        v1.execSQL("INSERT INTO deleted_messages VALUES(1,30,2,7,'old','voice',12,13)");
        v1.execSQL("INSERT INTO edited_messages VALUES(1,30,4,'a','b',9)");
        v1.execSQL("PRAGMA user_version=1");
        v1.close();
        NexogramArchiveDb legacy = new NexogramArchiveDb(null,0);
        assertEquals(2,legacy.getTotalCount());
        assertEquals(1,legacy.recent(0,Filter.ALL,10,0,"OLD").size());
        assertEquals("old",legacy.recent(0,Filter.ALL,10,0).get(0).text);
        assertTrue(legacy.deletedIn(30, NexogramHistory.window(List.of(1,3),i->i,3,0,0,false),false).isEmpty());
        assertEquals(0,db.getTotalCount());
        legacy.close();
    }
}
