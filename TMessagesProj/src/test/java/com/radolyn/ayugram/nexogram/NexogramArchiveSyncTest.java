package com.radolyn.ayugram.nexogram;

import org.junit.Test;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

import static com.radolyn.ayugram.nexogram.NexogramArchiveSync.*;
import static org.junit.Assert.*;

public class NexogramArchiveSyncTest {
    private static String deleted(long seq) {
        return "{\"seq\":" + seq + ",\"chat_id\":-4200000001,\"message_id\":9,"
                + "\"sender_id\":9007199254740993,\"kind\":\"deleted\",\"text\":\"Привет\","
                + "\"new_text\":null,\"message_date\":\"2026-01-01T04:30:00.923456+04:30\","
                + "\"observed_at\":\"2026-01-01T00:01:00Z\","
                + "\"vault_media\":{\"media_kind\":\"voice\",\"file_name\":null,"
                + "\"vault_chat_id\":1234,\"vault_message_id\":8}}";
    }

    private static String page(long owner, long next, boolean more, String events) {
        return "{" + (owner < 0 ? "" : "\"owner_user_id\":" + owner + ",")
                + "\"events\":[" + events + "],\"next_seq\":" + next + ",\"has_more\":" + more + "}";
    }

    private static class Memory implements Store {
        long cursor;
        final List<Event> rows = new ArrayList<>();
        @Override public long cursor() { return cursor; }
        @Override public int commit(long since, Page page) throws IOException {
            assertEquals(cursor, since);
            rows.addAll(page.events);
            cursor = page.next;
            return page.events.size();
        }
    }

    @Test public void decodesRustDatesBigIdsAndNullsExactly() throws Exception {
        Event e = parse(page(17, 7, false, deleted(7)), 17, 3).events.get(0);
        assertTrue(e.deleted);
        assertEquals(-4200000001L, e.dialog);
        assertEquals(9007199254740993L, e.sender);
        assertEquals("Привет", e.text);
        assertEquals("", e.replacement);
        assertEquals(1767225600, e.sent);
        assertEquals(60, e.observed - e.sent);
        assertEquals("voice", e.mediaKind);
        assertEquals("", e.fileName);
        assertEquals(1234, e.vaultDialog);
        assertEquals(8, e.vaultMessage);
    }

    @Test public void pagesCommitInOrderEvenWithOtherOwnersBetweenSequenceNumbers() throws Exception {
        Memory main = new Memory(), legacy = new Memory();
        int n = pull(10, (id, since) -> {
            if (id == 0) return page(0, 5, false, deleted(5));
            if (since == 0) return page(id, 4, true, deleted(1) + "," + deleted(4));
            assertEquals(4, since);
            return page(id, 9, false, deleted(9).replace("deleted", "edited").replace("null", "\"updated\""));
        }, main, legacy);
        assertEquals(4, n);
        assertEquals(9, main.cursor);
        assertEquals(5, legacy.cursor);
        assertFalse(main.rows.get(2).deleted);
        assertEquals("updated", main.rows.get(2).replacement);
        assertEquals(0, pull(10, (id, since) -> page(id, since, false, ""), main, legacy));
        assertEquals(3, main.rows.size());
    }

    @Test public void oldServerNeverPlacesUnverifiedRowsInAPersonalChat() throws Exception {
        Memory main = new Memory(), legacy = new Memory();
        List<Long> requests = new ArrayList<>();
        pull(42, (owner, since) -> {
            requests.add(since);
            return page(-1, 8, false, deleted(8));
        }, main, legacy);
        assertEquals(1, requests.size());
        assertTrue(main.rows.isEmpty());
        assertEquals(0, main.cursor);
        assertEquals(8, legacy.cursor);
        main.cursor = 3;
        requests.clear();
        pull(42, (owner, since) -> {
            requests.add(since);
            return page(-1, 9, false, deleted(9));
        }, main, legacy);
        assertEquals(java.util.Arrays.asList(3L, 8L), requests);
        assertEquals(3, main.cursor);
        assertEquals(2, legacy.rows.size());
    }

    @Test public void resumeAfterFailureNeverSkipsAnUncommittedPage() throws Exception {
        Memory main = new Memory(), legacy = new Memory();
        assertThrows(IOException.class, () -> pull(17, (owner, since) -> {
            if (since == 0) return page(owner, 5, true, deleted(5));
            throw new IOException("offline");
        }, main, legacy));
        assertEquals(5, main.cursor);
        assertEquals(1, pull(17, (owner, since) -> {
            if (owner == 0) return page(0, 0, false, "");
            assertEquals(5, since);
            return page(owner, 9, false, deleted(9));
        }, main, legacy));
        assertEquals(2, main.rows.size());
        Memory broken = new Memory() {
            @Override public int commit(long since, Page p) throws IOException { throw new IOException(); }
        };
        assertThrows(IOException.class, () -> pull(17, (o, s) -> page(o, 9, false, deleted(9)), broken, legacy));
        assertEquals(0, broken.cursor);
    }

    @Test public void wrongScopeStaleCursorsMalformedDatesAndBrokenPagesAreRejected() {
        for (String body : new String[]{page(22, 3, false, deleted(3)), page(11, 3, true, ""),
                page(11, 3, true, deleted(3) + "," + deleted(3)), page(11, 5, false, deleted(3)),
                page(11, 1, false, deleted(1)), page(11, 3, false, deleted(3).replace("deleted", "unknown")),
                page(11, 3, false, deleted(3).replace("2026-", "oops-")),
                page(11, 3, false, deleted(3).replace("\"message_id\":9", "\"message_id\":4294967297")),
                page(11, 3, false, deleted(3).replace("\"seq\":3", "\"seq\":3.8")), "{"}) {
            assertThrows(IOException.class, () -> parse(body, 11, 2));
        }
    }

    @Test public void foregroundRunsAgainButDoesNotStartConcurrentWork() {
        Gate gate = new Gate();
        assertTrue(gate.start(0, false));
        assertFalse(gate.start(10000, true));
        gate.finish(10000, true);
        assertFalse(gate.start(10010, false));
        assertTrue(gate.start(15000, false));
        gate.finish(15002, false);
        assertTrue(gate.start(15003, false));
        gate.finish(15004, true);
        assertTrue(gate.start(15005, true));
    }
}
