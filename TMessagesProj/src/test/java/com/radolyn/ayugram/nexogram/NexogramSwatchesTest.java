package com.radolyn.ayugram.nexogram;

import org.junit.Test;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import static org.junit.Assert.*;
import static com.radolyn.ayugram.nexogram.NexogramDesign.*;
import static com.radolyn.ayugram.nexogram.NexogramDesign.Slot.*;

public final class NexogramSwatchesTest {
    private static final int SKY = 0xff2255cc, RED = 0xffbc314c, GREEN = 0xff327057;

    @Test public void openingAndAcceptingWithoutEditingKeepsInheritanceAndOptOut() {
        NexogramDesign start = DEFAULT.withColor(ACCENT, SKY).theme(VIDEO).withColor(WAVE, GREEN);
        NexogramStudioSession session = new NexogramStudioSession(start);
        for (Slot slot : Slot.values()) {
            int raw = start.raw(slot), displayed = start.color(slot, SKY);
            session.change(session.preview(slot, NexogramSwatches.selection(raw, displayed, false)));
            assertEquals(start, session.value());
        }
        assertFalse(session.isDirty());
        assertFalse(session.canUndo());
        assertEquals(RED, start.withColor(ACCENT, RED).color(VOICE, GREEN));
        assertEquals(GREEN, start.withColor(ACCENT, RED).color(VIDEO, GREEN));
        assertEquals(SKY, NexogramSwatches.selection(INHERIT, SKY, true));
    }

    @Test public void pinnedThenRecentThenThemeWithoutDuplicatesOrThemeMarkers() {
        NexogramSwatches colors = NexogramSwatches.read(null);
        assertTrue(colors.toggle(RED));
        colors.remember(SKY);
        colors.remember(RED);
        NexogramDesign d = DEFAULT.withColor(ACCENT, SKY).withColor(VOICE, GREEN)
                .withColor(WALLPAPER, 0xffffffff).theme(CHIPS);
        List<Integer> row = colors.visible(d);
        assertEquals(Arrays.asList(RED, SKY, GREEN, 0xffffffff), row.subList(0, 4));
        assertFalse(row.contains(THEME));
        assertFalse(row.contains(INHERIT));
        assertEquals(row.size(), new HashSet<>(row).size());
        assertTrue(colors.toggle(RED));
        assertFalse(colors.isPinned(RED));
        colors.remember(SKY);
        assertEquals(SKY, (int) colors.visible(d).get(0));
    }

    @Test public void recentAndPinnedLimitsAreIndependentAndFavoritesNeverSilentlyDisappear() {
        NexogramSwatches colors = NexogramSwatches.read("");
        for (int i = 0; i < NexogramSwatches.MAX_PINNED; i++) assertTrue(colors.toggle(SKY + i));
        assertFalse(colors.toggle(RED));
        for (int i = 1; i <= 30; i++) colors.remember(GREEN + i);
        NexogramSwatches loaded = NexogramSwatches.read(colors.serialize());
        assertEquals(colors.serialize(), loaded.serialize());
        assertTrue(loaded.isPinned(SKY));
        assertFalse(loaded.isPinned(RED));
        List<Integer> row = loaded.visible(DEFAULT);
        assertEquals(GREEN + 30, (int) row.get(NexogramSwatches.MAX_PINNED));
        assertFalse(row.contains(GREEN + 1));
        assertTrue(loaded.toggle(SKY));
        assertTrue(loaded.toggle(RED));
        assertTrue(NexogramSwatches.read(loaded.serialize()).isPinned(RED));
    }

    @Test public void malformedStorageKeepsOnlyActualRgbValuesWithinTheLimits() {
        NexogramSwatches colors = NexogramSwatches.read("#bc314c,??,#BC314C|invalid,#2255CC");
        assertTrue(colors.isPinned(RED));
        assertTrue(colors.visible(DEFAULT).contains(SKY));
        assertFalse(colors.toggle(INHERIT));
        assertFalse(colors.toggle(THEME));
        colors.remember(0);
        colors.remember(0x00112233);
        assertEquals("#BC314C|#2255CC", colors.serialize());
        assertEquals("|", NexogramSwatches.read("#abcdef,".repeat(10000)).serialize());
        assertEquals("|", NexogramSwatches.read("bad|#bc314c|right").serialize());
    }
}
