package com.radolyn.ayugram.nexogram;

import org.junit.Test;
import static org.junit.Assert.*;
import static com.radolyn.ayugram.nexogram.NexogramDesign.*;
import static com.radolyn.ayugram.nexogram.NexogramThemeLibrary.Result.*;

public final class NexogramThemeLibraryTest {
    private final NexogramThemeLibrary library = NexogramThemeLibrary.read(null);
    private final NexogramThemeShare sapphire = NexogramThemeShare.capture(Preset.SAPPHIRE.design(), Shape.GEM);
    private final NexogramThemeShare forest = NexogramThemeShare.capture(Preset.CEDAR.design(), Shape.CLOVER_8);

    @Test public void savingAndLoadingKeepAllOverridesAndShapeButNeverSharePrivateNames() {
        NexogramDesign value = DEFAULT;
        for (Slot slot : Slot.values()) value = value.withColor(slot, 0xffc04050 + slot.ordinal());
        for (Level level : Level.values()) value = value.withLevel(level, level.ordinal() * 25);
        value = value.theme(Slot.SEND).inherit(Slot.WAVE);
        assertEquals(OK, library.add("Только для меня", NexogramThemeShare.capture(value, Shape.SOFTBURST)));
        NexogramThemeLibrary saved = NexogramThemeLibrary.read(library.serialize());
        NexogramThemeLibrary.Entry entry = saved.entries().get(0);
        assertEquals("Только для меня", entry.name);
        assertEquals(value, entry.theme.design);
        assertEquals(Shape.SOFTBURST, entry.theme.shape);
        assertFalse(entry.theme.link().contains("Только для меня"));
        assertTrue(entry.matches(value, Shape.SOFTBURST));
        assertFalse(entry.matches(value, Shape.CIRCLE));
        assertFalse(entry.matches(DEFAULT, Shape.SOFTBURST));
        assertEquals(library.serialize(), saved.serialize());
    }

    @Test public void duplicateNamesNeverOverwriteAndRenameCanChangeCase() {
        assertEquals(OK, library.add("  Моё   море  ", sapphire));
        assertEquals(EXISTS, library.add("МОЕ\u0308\u00a0МОРЕ", forest));
        assertEquals(OK, library.add("Лес", forest));
        NexogramThemeLibrary.Entry entry = library.entries().get(1);
        assertEquals("Моё море", entry.name);
        assertEquals(EXISTS, library.rename(entry, "лес"));
        assertEquals(INVALID, library.rename(entry, "\u202e"));
        assertEquals(OK, library.rename(entry, "МОЁ МОРЕ"));
        assertSame(sapphire, library.entries().get(1).theme);
        assertEquals("МОЁ МОРЕ", library.entries().get(1).name);
        assertEquals(2, library.entries().size());
    }

    @Test public void invalidNamesAndInvisibleSeparatorsAreNotPersisted() {
        for (String invalid : new String[]{null, "", "\u00A0  ", "\u200b", "\u200d", "\u0308", "a\tb", "a\nb",
                "a\u2028b", "abc\u202E", "\ud800", "\u0000", "a".repeat(33), "x".repeat(10000)}) {
            assertEquals(INVALID, library.add(invalid, forest));
        }
        assertEquals(OK, library.add("🌲".repeat(32), forest));
        assertEquals(OK, library.add("Тема 👩‍💻", sapphire));
        assertEquals(2, NexogramThemeLibrary.read(library.serialize()).entries().size());
    }

    @Test public void fullLibraryDoesNotEvictAnythingWithoutAnExplicitAction() {
        for (int i = 1; i <= NexogramThemeLibrary.MAX_ENTRIES; i++) {
            assertEquals(OK, library.add("Тема " + i, sapphire));
        }
        assertTrue(library.isFull());
        assertEquals(FULL, library.add("Ещё", forest));
        NexogramThemeLibrary.Entry oldest = library.entries().get(NexogramThemeLibrary.MAX_ENTRIES - 1);
        assertEquals("Тема 1", oldest.name);
        assertTrue(library.update(oldest, forest));
        assertFalse(library.update(oldest, sapphire));
        assertFalse(library.delete(oldest));
        assertSame(forest, library.entries().get(0).theme);
        assertEquals(NexogramThemeLibrary.MAX_ENTRIES, NexogramThemeLibrary.read(library.serialize()).entries().size());
        NexogramThemeLibrary maxed = NexogramThemeLibrary.read(null);
        for (int i = 1; i <= NexogramThemeLibrary.MAX_ENTRIES; i++) {
            NexogramDesign full = DEFAULT;
            for (Slot slot : Slot.values()) full = full.withColor(slot, 0xff102030 + slot.ordinal() * 3 + i);
            for (Level level : Level.values()) full = full.withLevel(level, (level.ordinal() * 17 + i) % 101);
            assertEquals(OK, maxed.add("Палитра " + i + " 🌲✨", NexogramThemeShare.capture(full, Shape.SOFTBURST)));
        }
        String bigSerialized = maxed.serialize();
        assertEquals(NexogramThemeLibrary.MAX_ENTRIES, NexogramThemeLibrary.read(bigSerialized).entries().size());
        assertTrue(library.delete(library.entries().get(0)));
        assertFalse(library.isFull());
        assertEquals(OK, library.add("Ещё", forest));
        assertEquals("Ещё", library.entries().get(0).name);
    }

    @Test public void damagedRecordsAndFutureLinksDoNotHideValidNeighbors() {
        String good = "Имя\t" + sapphire.link();
        NexogramThemeLibrary restored = NexogramThemeLibrary.read(
                "a\tgarbage\n" + good + "\nимя\t" + forest.link() + "\nX\t" + forest.link().replace("/v1/", "/v2/")
                        + "\nY\t\t" + forest.link() + "\nПарк\t" + forest.link());
        assertEquals(2, restored.entries().size());
        assertTrue(restored.entries().get(0).matches(sapphire.design, sapphire.shape));
        assertTrue(restored.entries().get(1).matches(forest.design, forest.shape));
        assertTrue(NexogramThemeLibrary.read("x".repeat(50000)).entries().isEmpty());
        assertThrows(UnsupportedOperationException.class, () -> restored.entries().clear());
    }

    @Test public void libraryIsIndependentFromTheDraftAndLoadingIsOneUndoStep() {
        NexogramStudioSession session = new NexogramStudioSession(DEFAULT);
        session.importTheme(sapphire);
        assertEquals(OK, library.add("Сапфир", NexogramThemeShare.capture(session.value(), session.shape())));
        session.change(DEFAULT);
        session.changeShape(Shape.ARCH);
        session.importTheme(library.entries().get(0).theme);
        assertTrue(library.delete(library.entries().get(0)));
        assertEquals(sapphire.design, session.value());
        assertEquals(sapphire.shape, session.shape());
        session.undo();
        assertEquals(DEFAULT, session.value());
        assertEquals(Shape.ARCH, session.shape());
    }
}
