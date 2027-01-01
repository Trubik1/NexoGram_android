package com.radolyn.ayugram.nexogram;

import org.junit.Test;
import java.util.EnumSet;

import static com.radolyn.ayugram.nexogram.NexogramDesign.*;
import static com.radolyn.ayugram.nexogram.NexogramStudioSession.*;
import static org.junit.Assert.*;

public class NexogramStudioSessionTest {
    @Test public void allControlsAreReachableExactlyOnce() {
        EnumSet<Slot> slots = EnumSet.noneOf(Slot.class);
        EnumSet<Level> levels = EnumSet.noneOf(Level.class);
        for (Section page : Section.values()) {
            for (Slot slot : page.colors) assertTrue(slot.name(), slots.add(slot));
            for (Level level : page.sliders) assertTrue(level.name(), levels.add(level));
        }
        assertEquals(EnumSet.allOf(Slot.class), slots);
        assertEquals(EnumSet.allOf(Level.class), levels);
    }

    @Test public void previewingASwatchNeverWritesToTheDraft() {
        NexogramDesign saved = Preset.CEDAR.design();
        NexogramStudioSession session = new NexogramStudioSession(saved);
        NexogramDesign preview = session.preview(Slot.ACCENT, 0xffc22538);
        assertEquals(0xffc22538, preview.color(Slot.CHAT_SCROLL, 0));
        assertEquals(saved, session.value());
        assertFalse(session.isDirty());
        session.change(preview);
        assertTrue(session.isDirty());
        session.undo();
        assertSame(saved, session.value());
        assertFalse(session.isDirty());
    }

    @Test public void sliderDragCountsAsOneActionAndResetIsReversible() {
        NexogramStudioSession session = new NexogramStudioSession(DEFAULT);
        session.change(Preset.GARNET.design());
        session.beginTracking();
        for (int i = 0; i <= 100; i++) session.setLevel(Level.DENSITY, i);
        session.endTracking();
        session.change(DEFAULT);
        session.undo();
        assertEquals(100, session.value().level(Level.DENSITY));
        session.undo();
        assertEquals(Preset.GARNET, session.value().preset());
        session.undo();
        assertFalse(session.canUndo());
        session.undo();
        assertFalse(session.isDirty());
    }

    @Test public void backgroundStrengthNeedsATintAndKeepsItsValueWhileHidden() {
        NexogramStudioSession session = new NexogramStudioSession(DEFAULT);
        assertFalse(session.isAvailable(Level.WALLPAPER_STRENGTH));
        assertTrue(session.isAvailable(Level.DENSITY));
        assertTrue(session.isAvailable(Level.BLUR));
        assertTrue(session.isAvailable(Level.BUBBLE_OPACITY));
        session.setLevel(Level.WALLPAPER_STRENGTH, 75);
        assertFalse(session.isDirty());
        session.change(session.preview(Slot.WALLPAPER, 0xff3388ff));
        assertTrue(session.isAvailable(Level.WALLPAPER_STRENGTH));
        session.setLevel(Level.WALLPAPER_STRENGTH, 75);
        assertEquals(191, session.value().wallpaperOverlay() >>> 24);
        session.change(session.preview(Slot.WALLPAPER, THEME));
        assertFalse(session.isAvailable(Level.WALLPAPER_STRENGTH));
        assertEquals(0, session.value().wallpaperOverlay());
        session.setLevel(Level.WALLPAPER_STRENGTH, -1);
        assertEquals(-1, session.value().level(Level.WALLPAPER_STRENGTH));
        session.undo();
        session.undo();
        assertEquals(75, session.value().level(Level.WALLPAPER_STRENGTH));
        assertTrue(session.isAvailable(Level.WALLPAPER_STRENGTH));
    }

    @Test public void themeResetAndParentInheritanceHaveDistinctMeanings() {
        NexogramStudioSession session = new NexogramStudioSession(Preset.SAPPHIRE.design());
        session.change(session.preview(Slot.VIDEO, THEME));
        assertFalse(session.value().has(Slot.RING));
        assertTrue(session.value().has(Slot.WAVE));
        session.change(session.preview(Slot.VIDEO, INHERIT));
        assertTrue(session.value().has(Slot.RING));
        assertFalse(session.isDirty());
        assertEquals(60, percent(Level.BUBBLE_OPACITY, 0));
        assertEquals(100, percent(Level.BUBBLE_OPACITY, 100));
        assertEquals(4, percent(Level.BUBBLE_RADIUS, 0));
        assertEquals(22, percent(Level.BUBBLE_RADIUS, 100));
        assertEquals(23, percent(Level.BLUR, 23));
        assertEquals(-1, percent(Level.BLUR, -1));
    }

    @Test public void shapeChangesAreDirtyUndoableAndResettable() {
        NexogramStudioSession session = new NexogramStudioSession(DEFAULT, Shape.CIRCLE);
        assertFalse(session.isDirty());
        session.changeShape(Shape.FLOWER);
        assertTrue(session.isDirty());
        assertEquals(Shape.FLOWER, session.shape());
        assertTrue(session.canUndo());
        session.undo();
        assertEquals(Shape.CIRCLE, session.shape());
        assertFalse(session.isDirty());
        session.changeShape(Shape.COOKIE_6);
        session.change(Preset.AMETHYST.design());
        session.resetAll();
        assertEquals(DEFAULT, session.value());
        assertEquals(Shape.CIRCLE, session.shape());
        session.undo();
        assertEquals(Preset.AMETHYST, session.value().preset());
        assertEquals(Shape.COOKIE_6, session.shape());
    }

    @Test public void redoRestoresWholeImportedThemeAndARealNewEditForksHistory() {
        NexogramStudioSession s = new NexogramStudioSession(DEFAULT);
        s.changeShape(Shape.ARCH);
        NexogramThemeShare saved = NexogramThemeShare.capture(Preset.CEDAR.design(), Shape.CLOVER_8);
        s.importTheme(saved);
        assertFalse(s.canRedo());
        s.undo();
        assertSame(DEFAULT, s.value());
        assertEquals(Shape.ARCH, s.shape());
        assertTrue(s.canRedo());
        s.changeShape(Shape.ARCH);
        s.change(DEFAULT);
        s.beginTracking();
        s.setLevel(Level.BLUR, 70);
        s.setLevel(Level.BLUR, -1);
        s.endTracking();
        assertTrue(s.canRedo());
        s.redo();
        assertSame(saved.design, s.value());
        assertEquals(saved.shape, s.shape());
        s.undo();
        s.changeShape(Shape.GEM);
        assertFalse(s.canRedo());
        s.redo();
        assertEquals(Shape.GEM, s.shape());
    }

    @Test public void aLongSliderDragIsAlsoOneRedoAndHistoryStaysBounded() {
        NexogramStudioSession s = new NexogramStudioSession(DEFAULT);
        s.beginTracking();
        for (int i = 0; i <= 100; i++) s.setLevel(Level.BUBBLE_RADIUS, i);
        s.endTracking();
        s.undo();
        assertFalse(s.canUndo());
        assertFalse(s.isDirty());
        s.redo();
        assertEquals(100, s.value().level(Level.BUBBLE_RADIUS));
        assertFalse(s.canRedo());
        for (int i = 0; i < 80; i++) s.setLevel(Level.BLUR, i);
        int undos = 0, redos = 0;
        while (s.canUndo()) { s.undo(); undos++; }
        assertEquals(48, undos);
        assertEquals(31, s.value().level(Level.BLUR));
        while (s.canRedo()) { s.redo(); redos++; }
        assertEquals(48, redos);
        assertEquals(79, s.value().level(Level.BLUR));
    }

    @Test public void resetOnlyTouchesTheChosenSectionAndCanBeReversed() {
        NexogramDesign start = DEFAULT;
        for (Slot slot : Slot.values()) start = start.withColor(slot, 0xffc03040 + slot.ordinal());
        for (Level level : Level.values()) start = start.withLevel(level, 49);
        for (Section section : Section.values()) {
            NexogramStudioSession s = new NexogramStudioSession(start, Shape.ARCH);
            assertTrue(s.canReset(section));
            s.reset(section);
            assertFalse(s.canReset(section));
            assertEquals(section == Section.PALETTE ? Shape.CIRCLE : Shape.ARCH, s.shape());
            for (Slot slot : Slot.values()) assertEquals(section.colors.contains(slot)
                    ? INHERIT : start.raw(slot), s.value().raw(slot));
            for (Level level : Level.values()) assertEquals(section.sliders.contains(level)
                    ? -1 : start.level(level), s.value().level(level));
            s.reset(section);
            s.undo();
            assertFalse(s.isDirty());
            s.redo();
            assertFalse(s.canReset(section));
        }
    }

    @Test public void presetsAndBubblePairsPreserveUnrelatedManualChoices() {
        NexogramDesign base = DEFAULT.withColor(Slot.VOICE, 0xffca1523).theme(Slot.SEND)
                .withColor(Slot.INCOMING_TEXT, 0xff461109).withColor(Slot.OUTGOING, 0xffab9109)
                .withLevel(Level.BUBBLE_RADIUS, 83).withLevel(Level.BUBBLE_OPACITY, 50);
        for (Preset preset : Preset.values()) {
            NexogramDesign d = preset.applyTo(base);
            assertTrue(preset.matchesPalette(d));
            assertFalse(preset.matchesPalette(d.withColor(Slot.ACCENT, 0xff070809)));
            assertEquals(preset.design(), preset.applyTo(DEFAULT));
            assertEquals(base.raw(Slot.VOICE), d.raw(Slot.VOICE));
            assertEquals(THEME, d.raw(Slot.SEND));
            assertEquals(base.raw(Slot.OUTGOING), d.raw(Slot.OUTGOING));
            assertEquals(83, d.level(Level.BUBBLE_RADIUS));
            assertEquals(50, d.level(Level.BUBBLE_OPACITY));
            assertEquals(base.raw(Slot.INCOMING_TEXT), BubblePair.GARNET.apply(d, true).raw(Slot.INCOMING_TEXT));
            assertEquals(preset.accent, d.color(Slot.CURSOR, 0));
        }
    }
}
