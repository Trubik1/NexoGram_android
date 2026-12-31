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

    private final ArrayDeque<NexogramDesign> history = new ArrayDeque<>();
    private final ArrayDeque<Shape> shapeHistory = new ArrayDeque<>();
    private final NexogramDesign saved;
    private final Shape savedShape;
    private NexogramDesign draft, tracking;
    private Shape draftShape, trackingShape;

    public NexogramStudioSession(NexogramDesign current) {
        this(current, Shape.CIRCLE);
    }

    public NexogramStudioSession(NexogramDesign current, Shape currentShape) {
        saved = draft = current;
        savedShape = draftShape = currentShape == null ? Shape.CIRCLE : currentShape;
    }

    public NexogramDesign value() { return draft; }
    public Shape shape() { return draftShape; }
    public boolean isDirty() { return !draft.equals(saved) || draftShape != savedShape; }
    public boolean canUndo() { return !history.isEmpty(); }

    public NexogramDesign preview(Slot slot, int color) {
        return color == THEME ? draft.theme(slot) : draft.withColor(slot, color);
    }

    public void change(NexogramDesign next) {
        if (next.equals(draft)) return;
        if (tracking == null) remember(draft, draftShape);
        draft = next;
    }

    public void changeShape(Shape next) {
        Shape target = next == null ? Shape.CIRCLE : next;
        if (target == draftShape) return;
        if (tracking == null) remember(draft, draftShape);
        draftShape = target;
    }

    /** Import the whole draft in one step, preserving any edits made before import. */
    public void importTheme(NexogramThemeShare theme) {
        endTracking();
        if (draft.equals(theme.design) && draftShape == theme.shape) return;
        remember(draft, draftShape);
        draft = theme.design;
        draftShape = theme.shape;
    }

    public void resetAll() {
        if (DEFAULT.equals(draft) && draftShape == Shape.CIRCLE) return;
        if (tracking == null) remember(draft, draftShape);
        draft = DEFAULT;
        draftShape = Shape.CIRCLE;
    }

    public boolean isAvailable(Level level) {
        return level != WALLPAPER_STRENGTH || draft.has(WALLPAPER);
    }

    public void setLevel(Level level, int value) {
        if (value < 0 || isAvailable(level)) change(draft.withLevel(level, value));
    }

    private void remember(NexogramDesign previous, Shape prevShape) {
        if (history.size() >= 48) {
            history.removeFirst();
            shapeHistory.removeFirst();
        }
        history.addLast(previous);
        shapeHistory.addLast(prevShape);
    }

    public void beginTracking() {
        if (tracking == null) {
            tracking = draft;
            trackingShape = draftShape;
        }
    }

    public void endTracking() {
        if (tracking != null && (!draft.equals(tracking) || draftShape != trackingShape)) {
            remember(tracking, trackingShape);
        }
        tracking = null;
        trackingShape = null;
    }

    public void undo() {
        endTracking();
        if (canUndo()) {
            draft = history.removeLast();
            draftShape = shapeHistory.removeLast();
        }
    }

    public static int percent(Level level, int value) {
        if (level == BUBBLE_OPACITY && value >= 0) return 60 + Math.round(0.4f * value);
        if (level == BUBBLE_RADIUS && value >= 0) return 4 + Math.round(18f * value / 100f);
        return value;
    }
}
