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
}
