package com.radolyn.ayugram.nexogram;

import org.junit.Test;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import static org.junit.Assert.*;
import static com.radolyn.ayugram.nexogram.NexogramArchiveEndpoint.*;

public class NexogramArchiveEndpointTest {
    @Test public void rejectsAttachmentsWithoutExplicitConfirmationOfAccount() {
        assertTrue(matchesOwner(7000000007L, "7000000007"));
        assertFalse(matchesOwner(7000000007L, "7000000008"));
        assertFalse(matchesOwner(7000000007L, null));
        assertFalse(matchesOwner(0, "0"));
    }

    @Test public void stablePathsIncludeSignedDialogAndTelegramId() {
        assertEquals("https://archive.invalid/path/api/v1/sync?owner_user_id=9000000012&since=4000000100&limit=150",
                page("https://archive.invalid/path/", 9000000012L, 4000000100L));
        assertEquals("https://archive.invalid/api/v1/media/-4444444444/3?owner_user_id=41",
                media("https://archive.invalid", 41, -4444444444L, 3));
        assertThrows(IllegalArgumentException.class, () -> media("https://archive.invalid", 0, 7, 9));
        assertEquals("http://127.0.0.1:8080", server("http://127.0.0.1:8080///"));
    }

    @Test public void doesNotPersistCredentialsOrSendBearerOverCleartext() {
        for (String invalid : new String[]{"https://user@archive.invalid", "https://archive.invalid?key=1",
                "https://archive.invalid#x", "http://archive.invalid", "https:invalid", "file:///tmp/archive"}) {
            assertThrows(IllegalArgumentException.class, () -> server(invalid));
        }
    }

    @Test public void capsChunkedResponsesAsWellAsContentLength() throws Exception {
        byte[] bytes = {1,2,3};
        assertArrayEquals(bytes,read(new ByteArrayInputStream(bytes), -1,3));
        assertThrows(IOException.class, () -> read(new ByteArrayInputStream(bytes), -1,2));
        assertThrows(IOException.class, () -> read(new ByteArrayInputStream(bytes), 4,3));
    }
}
