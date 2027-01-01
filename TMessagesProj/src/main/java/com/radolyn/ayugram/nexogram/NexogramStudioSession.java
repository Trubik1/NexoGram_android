package com.radolyn.ayugram.nexogram;

import java.util.ArrayDeque;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import static com.radolyn.ayugram.nexogram.NexogramDesign.*;
import static com.radolyn.ayugram.nexogram.NexogramDesign.Slot.*;
import static com.radolyn.ayugram.nexogram.NexogramDesign.Level.*;

/** Draft edits stay here until the user applies them. Dragging a thumb takes one undo step. */
public final class NexogramStudioSession {
    public enum Section {
        PALETTE(new Slot[]{ACCENT, BUTTONS, SLIDERS, CHIPS}),
        RECORDING(new Slot[]{VOICE, VIDEO, RING, WAVE, RECORD_CONTROLS, DICTATION}),
        INPUT(new Slot[]{INPUT_ICONS, CURSOR, SEND, FOCUS, INPUT_SCROLL}),
        CHAT(new Slot[]{INCOMING, INCOMING_TEXT, OUTGOING, OUTGOING_TEXT, CHAT_SCROLL}, BUBBLE_OPACITY, BUBBLE_RADIUS),
        GLASS_PANEL(new Slot[]{GLASS, WALLPAPER}, DENSITY, BLUR, WALLPAPER_STRENGTH);

        public final List<Slot> colors;
        public final List<Level> sliders;

        Section(Slot[] slots, Level... levels) {
            colors = Collections.unmodifiableList(Arrays.asList(slots));
            sliders = Collections.unmodifiableList(Arrays.asList(levels));
        }
    }

    private static final int MAX_HISTORY = 48;
    private final ArrayDeque<NexogramThemeShare> history = new ArrayDeque<>();
    private final ArrayDeque<NexogramThemeShare> future = new ArrayDeque<>();
    private final NexogramThemeShare saved;
    private NexogramThemeShare draft, tracking;

    public NexogramStudioSession(NexogramDesign current) {
        this(current, Shape.CIRCLE);
    }

    public NexogramStudioSession(NexogramDesign current, Shape currentShape) {
        saved = draft = NexogramThemeShare.capture(current, currentShape == null ? Shape.CIRCLE : currentShape);
    }

    public NexogramDesign value() { return draft.design; }
    public Shape shape() { return draft.shape; }
    public boolean isDirty() { return !same(saved); }
    public boolean canUndo() { return !history.isEmpty(); }
    public boolean canRedo() { return !future.isEmpty() && (tracking == null || same(tracking)); }

    private boolean same(NexogramThemeShare other) {
        return draft.shape == other.shape && draft.design.equals(other.design);
    }

    public NexogramDesign preview(Slot slot, int color) {
        return color == THEME ? value().theme(slot) : value().withColor(slot, color);
    }

    private void replace(NexogramThemeShare next) {
        if (same(next)) return;
        if (tracking == null) remember(draft);
        draft = next;
    }

    public void change(NexogramDesign next) {
        replace(NexogramThemeShare.capture(next, shape()));
    }

    public void changeShape(Shape next) {
        replace(NexogramThemeShare.capture(value(), next == null ? Shape.CIRCLE : next));
    }

    /** Import the whole draft in one step, preserving any edits made before import. */
    public void importTheme(NexogramThemeShare theme) {
        endTracking();
        replace(theme);
    }

    public void resetAll() {
        replace(NexogramThemeShare.capture(DEFAULT, Shape.CIRCLE));
    }

    public boolean canReset(Section section) {
        for (Slot slot : section.colors) if (value().raw(slot) != INHERIT) return true;
        for (Level level : section.sliders) if (value().level(level) >= 0) return true;
        return section == Section.PALETTE && shape() != Shape.CIRCLE;
    }

    public void reset(Section section) {
        NexogramDesign next = value();
        for (Slot slot : section.colors) next = next.inherit(slot);
        for (Level level : section.sliders) next = next.withLevel(level, -1);
        replace(NexogramThemeShare.capture(next, section == Section.PALETTE ? Shape.CIRCLE : shape()));
    }

    public boolean isAvailable(Level level) {
        return level != WALLPAPER_STRENGTH || value().has(WALLPAPER);
    }

    public void setLevel(Level level, int value) {
        if (value < 0 || isAvailable(level)) change(value().withLevel(level, value));
    }

    private void remember(NexogramThemeShare previous) {
        future.clear();
        if (history.size() >= MAX_HISTORY) history.removeFirst();
        history.addLast(previous);
    }

    public void beginTracking() {
        if (tracking == null) tracking = draft;
    }

    public void endTracking() {
        if (tracking != null && !same(tracking)) remember(tracking);
        tracking = null;
    }

    public void undo() {
        endTracking();
        if (history.isEmpty()) return;
        future.addLast(draft);
        draft = history.removeLast();
    }

    public void redo() {
        endTracking();
        if (future.isEmpty()) return;
        history.addLast(draft);
        draft = future.removeLast();
    }

    public static int percent(Level level, int value) {
        if (level == BUBBLE_OPACITY && value >= 0) return 60 + Math.round(0.4f * value);
        if (level == BUBBLE_RADIUS && value >= 0) return 4 + Math.round(18f * value / 100f);
        return value;
    }
}
