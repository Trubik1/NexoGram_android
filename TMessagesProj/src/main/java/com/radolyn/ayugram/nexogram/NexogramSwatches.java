package com.radolyn.ayugram.nexogram;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;

import static com.radolyn.ayugram.nexogram.NexogramDesign.*;

/** Local palette shared by the theme and QR color pickers. No clipboard access. */
final class NexogramSwatches {
    static final int MAX_PINNED = 8, MAX_RECENT = 10;
    private final ArrayList<Integer> pins = new ArrayList<>();
    private final ArrayList<Integer> recent = new ArrayList<>();

    private NexogramSwatches() {}

    // The sample displays a resolved RGB. Accepting it untouched must retain INHERIT / THEME.
    static int selection(int original, int displayed, boolean edited) {
        return edited ? displayed : original;
    }

    boolean isPinned(int color) {
        return pins.contains(color);
    }

    boolean toggle(int color) {
        if (pins.remove(Integer.valueOf(color))) return true;
        if ((color >>> 24) != 255 || pins.size() >= MAX_PINNED) return false;
        pins.add(0, color);
        return true;
    }

    void remember(int color) {
        if ((color >>> 24) != 255) return;
        recent.remove(Integer.valueOf(color));
        recent.add(0, color);
        if (recent.size() > MAX_RECENT) recent.remove(MAX_RECENT);
    }

    List<Integer> visible(NexogramDesign design) {
        LinkedHashSet<Integer> row = new LinkedHashSet<>(pins);
        row.addAll(recent);
        for (Slot slot : Slot.values()) {
            int color = design.raw(slot);
            if (color != INHERIT && color != THEME) row.add(color);
        }
        for (Preset preset : Preset.values()) row.add(preset.accent);
        return new ArrayList<>(row);
    }

    String serialize() {
        return encode(pins) + "|" + encode(recent);
    }

    private static String encode(List<Integer> colors) {
        StringBuilder data = new StringBuilder();
        for (int color : colors) {
            if (data.length() > 0) data.append(',');
            data.append(hex(color));
        }
        return data.toString();
    }

    static NexogramSwatches read(String data) {
        NexogramSwatches result = new NexogramSwatches();
        if (data == null || data.length() > 256) return result;
        int split = data.indexOf('|');
        if (split < 0 || data.lastIndexOf('|') != split) return result;
        decode(data.substring(0, split), result.pins, MAX_PINNED);
        decode(data.substring(split + 1), result.recent, MAX_RECENT);
        return result;
    }

    private static void decode(String data, List<Integer> colors, int limit) {
        for (String token : data.split(",")) {
            int color = parseHex(token);
            if (color != 0 && !colors.contains(color)) colors.add(color);
            if (colors.size() >= limit) break;
        }
    }
}
