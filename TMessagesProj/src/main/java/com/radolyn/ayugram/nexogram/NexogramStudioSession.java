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
        CHAT(new Slot[]{INCOMING, OUTGOING, CHAT_SCROLL}, BUBBLE_OPACITY),
        GLASS_PANEL(new Slot[]{GLASS, WALLPAPER}, DENSITY, BLUR, WALLPAPER_STRENGTH);

        public final List<Slot> colors;
        public final List<Level> sliders;

        Section(Slot[] slots, Level... levels) {
            colors = Collections.unmodifiableList(Arrays.asList(slots));
            sliders = Collections.unmodifiableList(Arrays.asList(levels));
        }
    }

    private final ArrayDeque<NexogramDesign> history = new ArrayDeque<>();
    private final NexogramDesign saved;
    private NexogramDesign draft, tracking;

    public NexogramStudioSession(NexogramDesign current) {
        saved = draft = current;
    }

    public NexogramDesign value() { return draft; }
    public boolean isDirty() { return !draft.equals(saved); }
    public boolean canUndo() { return !history.isEmpty(); }

    public NexogramDesign preview(Slot slot, int color) {
        return color == THEME ? draft.theme(slot) : draft.withColor(slot, color);
    }

    public void change(NexogramDesign next) {
        if (next.equals(draft)) return;
        if (tracking == null) remember(draft);
        draft = next;
    }

    public boolean isAvailable(Level level) {
        return level != WALLPAPER_STRENGTH || draft.has(WALLPAPER);
    }

    public void setLevel(Level level, int value) {
        if (value < 0 || isAvailable(level)) change(draft.withLevel(level, value));
    }

    private void remember(NexogramDesign previous) {
        if (history.size() >= 48) history.removeFirst();
        history.addLast(previous);
    }

    public void beginTracking() {
        if (tracking == null) tracking = draft;
    }

    public void endTracking() {
        if (tracking != null && !draft.equals(tracking)) remember(tracking);
        tracking = null;
    }

    public void undo() {
        endTracking();
        if (canUndo()) draft = history.removeLast();
    }

    public static int percent(Level level, int value) {
        return level == BUBBLE_OPACITY && value >= 0 ? 60 + Math.round(0.4f * value) : value;
    }
}
