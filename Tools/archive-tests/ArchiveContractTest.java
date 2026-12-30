package com.radolyn.ayugram.nexogram;

import com.google.gson.JsonArray;
import com.google.gson.JsonParser;

import org.junit.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import static com.radolyn.ayugram.nexogram.NexogramArchiveDb.*;
import static com.radolyn.ayugram.nexogram.NexogramArchiveSync.*;
import static org.junit.Assert.*;

/** Uses the same wire contract as the Rust router's mobile_sync_wire_contract test. */
public class ArchiveContractTest {
    private static final String SERVER = "https://fixture.invalid";
    private static final long OWNER = 7_000_000_007L;

    @Test public void resumeARealTwoPageConversationAfterTheProcessRestarts() throws Exception {
        JsonArray pages = JsonParser.parseString(Files.readString(Path.of(System.getProperty("archive.fixture")))).getAsJsonArray();
        NexogramArchiveDb first = new NexogramArchiveDb(null, OWNER);
        NexogramArchiveDb legacy = new NexogramArchiveDb(null, 0);
        Store account = first.store(SERVER, true, true, () -> true);
        Store before = legacy.store(SERVER, true, true, () -> true);
        assertThrows(IOException.class, () -> pull(OWNER, (owner, since) -> {
            assertEquals(OWNER, owner);
            if (since == 1) throw new IOException("lost signal");
            assertEquals(0, since);
            return pages.get(0).toString();
        }, account, before));
        assertEquals(1, account.cursor());
        assertEquals(1, first.getTotalCount());
        first.close();

        NexogramArchiveDb phone = new NexogramArchiveDb(null, OWNER);
        Store again = phone.store(SERVER, true, true, () -> true);
        List<Long> offsets = new ArrayList<>();
        Transport resume = (owner, since) -> {
            if (owner == 0) return pages.get(3).toString();
            assertEquals(OWNER, owner);
            offsets.add(since);
            return pages.get((int) since).toString();
        };
        assertEquals(1, pull(OWNER, resume, again, before));
        assertEquals(0, pull(OWNER, resume, again, before));
        assertEquals(List.of(1L, 2L), offsets);
        assertEquals(2, phone.getTotalCount());
        assertEquals(2, again.cursor());
        assertEquals(0, before.cursor());

        long dialog = -4_200_000_001L;
        Entry row = phone.find(dialog, 41);
        assertEquals("После правки", row.text);
        assertEquals("voice", row.media);
        assertEquals("audio.ogg", row.fileName);
        assertEquals(-1009, row.vaultDialog);
        assertEquals(8, row.vaultMessage);
        assertEquals(9_007_199_254_740_993L, row.sender);
        assertEquals(1_767_225_600, row.sent);
        assertEquals(1_767_225_720, row.observed);
        assertNull(phone.find(-dialog, 41));
        assertEquals("До правки",phone.recent(dialog,Filter.EDITED,10,0).get(0).text);
        NexogramHistory.Window w = NexogramHistory.window(List.of(42,40), i -> i, 0, 0, 0, false);
        assertEquals(41,phone.deletedIn(dialog,w,false).get(0).message);
        phone.close();
        legacy.close();
    }
}
