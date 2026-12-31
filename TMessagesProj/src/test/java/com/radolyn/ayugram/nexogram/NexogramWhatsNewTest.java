package com.radolyn.ayugram.nexogram;

import org.junit.Test;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import static org.junit.Assert.*;

public class NexogramWhatsNewTest {
    @Test public void releasesAreNewestFirstWithUniqueNonEmptyItems() {
        List<NexogramWhatsNewData.PatchRelease> releases = NexogramWhatsNewData.releases();
        assertTrue(releases.size() >= 3);
        Set<String> ids = new HashSet<>();
        int prevVersion = Integer.MAX_VALUE;
        for (NexogramWhatsNewData.PatchRelease r : releases) {
            assertTrue("Releases must be strictly descending", r.versionCode < prevVersion);
            prevVersion = r.versionCode;
            assertFalse(r.headline.trim().isEmpty());
            assertFalse(r.items.isEmpty());
            for (NexogramWhatsNewData.CheckItem item : r.items) {
                assertTrue("Duplicate id: " + item.id, ids.add(item.id));
                assertFalse(item.title.trim().isEmpty());
                assertFalse(item.howToCheck.trim().isEmpty());
                assertFalse(item.tag.trim().isEmpty());
            }
        }
    }

    @Test public void versionNormalizationAndAutoShowWork() {
        assertEquals(73525, NexogramWhatsNewData.normalizeVersionCode(7352));
        assertEquals(73525, NexogramWhatsNewData.normalizeVersionCode(73525));
        assertEquals(0, NexogramWhatsNewData.normalizeVersionCode(0));
        assertTrue(NexogramWhatsNewData.shouldAutoShow(7353, 7352));
        assertTrue(NexogramWhatsNewData.shouldAutoShow(73535, 73525));
        assertFalse(NexogramWhatsNewData.shouldAutoShow(73525, 73525));
        assertFalse(NexogramWhatsNewData.shouldAutoShow(73515, 73525));
        assertEquals(73525, NexogramWhatsNewData.releaseForVersion(7352).versionCode);
        assertEquals(NexogramWhatsNewData.latestRelease().versionCode,
                NexogramWhatsNewData.releaseForVersion(99999).versionCode);
    }

    @Test public void checklistProgressAndStorageRoundTrip() {
        NexogramWhatsNewData.PatchRelease latest = NexogramWhatsNewData.latestRelease();
        Set<String> checked = new HashSet<>();
        assertEquals(0, NexogramWhatsNewData.checkedCount(latest, checked));
        assertEquals(0f, NexogramWhatsNewData.progressFraction(latest, checked), 0.0001f);

        checked.add(latest.items.get(0).id);
        checked.add(latest.items.get(1).id);
        checked.add("stale_other_id");
        assertEquals(2, NexogramWhatsNewData.checkedCount(latest, checked));
        assertEquals(2f / latest.items.size(), NexogramWhatsNewData.progressFraction(latest, checked), 0.0001f);

        String encoded = NexogramWhatsNewData.encodeCheckedSet(checked);
        assertEquals(checked, NexogramWhatsNewData.decodeCheckedSet(encoded));
    }

    @Test public void parsesServerChangelogLinesCleanly() {
        List<String> lines = NexogramWhatsNewData.parseServerChangelogLines(
                "- Первое\n• Второе\n\n* Третье\nЧетвёртое");
        assertEquals(4, lines.size());
        assertEquals("Первое", lines.get(0));
        assertEquals("Второе", lines.get(1));
        assertEquals("Третье", lines.get(2));
        assertEquals("Четвёртое", lines.get(3));
        assertTrue(NexogramWhatsNewData.parseServerChangelogLines("  \n ").isEmpty());
    }
}
