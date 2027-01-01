package com.radolyn.ayugram.nexogram;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

public class NexogramSpyPolicyTest {

    @Test
    public void keepDeletedMessageWhenEnabledAndNotScheduled() {
        assertTrue(NexogramSpyPolicy.shouldKeepDeletedMessage(true, false));
        assertFalse(NexogramSpyPolicy.shouldKeepDeletedMessage(true, true));
        assertFalse(NexogramSpyPolicy.shouldKeepDeletedMessage(false, false));
        assertFalse(NexogramSpyPolicy.shouldKeepDeletedMessage(false, true));
    }

    @Test
    public void overwriteDeletedEntryNeverErasesRicherData() {
        assertTrue(NexogramSpyPolicy.shouldOverwriteDeletedEntry("", "", "hello", ""));
        assertTrue(NexogramSpyPolicy.shouldOverwriteDeletedEntry(null, null, "", "photo"));
        assertFalse(NexogramSpyPolicy.shouldOverwriteDeletedEntry("hello", "", "", ""));
        assertFalse(NexogramSpyPolicy.shouldOverwriteDeletedEntry("", "round", "", ""));
        assertTrue(NexogramSpyPolicy.shouldOverwriteDeletedEntry("", "photo", "caption", "photo"));
        assertTrue(NexogramSpyPolicy.shouldOverwriteDeletedEntry("caption", "", "caption", "video"));
        assertFalse(NexogramSpyPolicy.shouldOverwriteDeletedEntry("old", "photo", "new", "photo"));
    }

    @Test
    public void saveEditRequiresEnabledAndActualChange() {
        assertFalse(NexogramSpyPolicy.shouldSaveEdit(false, "a", "b"));
        assertFalse(NexogramSpyPolicy.shouldSaveEdit(true, "", ""));
        assertFalse(NexogramSpyPolicy.shouldSaveEdit(true, null, ""));
        assertFalse(NexogramSpyPolicy.shouldSaveEdit(true, "same", "same"));
        assertTrue(NexogramSpyPolicy.shouldSaveEdit(true, "before", "after"));
        assertTrue(NexogramSpyPolicy.shouldSaveEdit(true, "", "added"));
        assertTrue(NexogramSpyPolicy.shouldSaveEdit(true, "removed", ""));
    }

    @Test
    public void resolveMediaKindPrioritizesSpecificTypes() {
        assertEquals("photo", NexogramSpyPolicy.resolveMediaKind(true, false, false, false, false, false, true));
        assertEquals("round", NexogramSpyPolicy.resolveMediaKind(false, true, false, false, true, true, true));
        assertEquals("voice", NexogramSpyPolicy.resolveMediaKind(false, false, true, false, false, true, true));
        assertEquals("gif", NexogramSpyPolicy.resolveMediaKind(false, false, false, true, true, true, true));
        assertEquals("video", NexogramSpyPolicy.resolveMediaKind(false, false, false, false, true, true, true));
        assertEquals("document", NexogramSpyPolicy.resolveMediaKind(false, false, false, false, false, true, true));
        assertEquals("media", NexogramSpyPolicy.resolveMediaKind(false, false, false, false, false, false, true));
        assertEquals("", NexogramSpyPolicy.resolveMediaKind(false, false, false, false, false, false, false));
    }

    @Test
    public void antiTtlChecksBothMediaAndOwnerTtlAndPreventsLocalWipe() {
        assertFalse(NexogramSpyPolicy.shouldSaveAntiTtl(false, 10, 0x7FFFFFFF));
        assertFalse(NexogramSpyPolicy.shouldSaveAntiTtl(true, 0, 0));
        assertTrue(NexogramSpyPolicy.shouldSaveAntiTtl(true, 5, 0));
        assertTrue(NexogramSpyPolicy.shouldSaveAntiTtl(true, 0, 0x7FFFFFFF));
        assertTrue(NexogramSpyPolicy.shouldSaveAntiTtl(true, 0, 15));
        assertTrue(NexogramSpyPolicy.shouldPreventLocalShowOnceDelete(true));
        assertFalse(NexogramSpyPolicy.shouldPreventLocalShowOnceDelete(false));
    }

    @Test
    public void secretPathAndMimeAndExtensionResolution() {
        assertEquals("/a.mp4", NexogramSpyPolicy.pickExistingSecretPath("/a.mp4", true, "/b.mp4", true, "/b.mp4.enc", true));
        assertEquals("/b.mp4", NexogramSpyPolicy.pickExistingSecretPath("", false, "/b.mp4", true, "/b.mp4.enc", true));
        assertEquals("/b.mp4.enc", NexogramSpyPolicy.pickExistingSecretPath(null, false, "/b.mp4", false, "/b.mp4.enc", true));
        assertNull(NexogramSpyPolicy.pickExistingSecretPath(null, false, "/b.mp4", false, "/b.mp4.enc", false));

        assertEquals(".mp4", NexogramSpyPolicy.extensionForMedia("video.mp4.enc", true, false));
        assertEquals(".ogg", NexogramSpyPolicy.extensionForMedia("voice_note", false, true));
        assertEquals(".jpg", NexogramSpyPolicy.extensionForMedia("", false, false));

        assertEquals("video/*", NexogramSpyPolicy.mimeTypeForFileName("ttl_1_2.mp4.enc"));
        assertEquals("audio/*", NexogramSpyPolicy.mimeTypeForFileName("ttl_1_2.ogg"));
        assertEquals("audio/*", NexogramSpyPolicy.mimeTypeForFileName("ttl_1_2.opus"));
        assertEquals("image/*", NexogramSpyPolicy.mimeTypeForFileName("ttl_1_2.jpg"));
    }
}
