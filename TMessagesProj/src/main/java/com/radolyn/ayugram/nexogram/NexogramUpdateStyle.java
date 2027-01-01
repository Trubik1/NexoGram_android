package com.radolyn.ayugram.nexogram;

import static com.radolyn.ayugram.nexogram.NexogramDesign.*;

/** Presentation rules for the update dialog. No download or installation state lives here. */
final class NexogramUpdateStyle {
    final int background, text, secondary, progress, button, onButton;
    private final NexogramDesign design;
    private final boolean dark;

    NexogramUpdateStyle(NexogramDesign design, boolean dark) {
        this.design = design;
        this.dark = dark;
        background = dark ? 0xff181f29 : 0xfff8faff;
        text = dark ? 0xfff1f5f9 : 0xff152338;
        secondary = dark ? 0xffd0dbe8 : 0xff334155;
        button = design.color(Slot.BUTTONS, 0xff1666cf);
        onButton = foreground(button);
        progress = readable(design.color(Slot.SLIDERS, button), background, 3.5);
    }

    /** Local glass may sit above a bright photo, so maintain contrast under release notes. */
    int frosted(int base) {
        int glass = design.glass(base);
        int rgb = glass | 0xff000000;
        int worst = dark ? 0xffffffff : 0xff000000;
        int alpha = glass >>> 24;
        while (alpha < 255 && contrast(secondary, blend(worst, rgb, alpha / 255f)) < 4.5) {
            alpha = Math.min(255, alpha + 4);
        }
        return (alpha << 24) | (rgb & 0x00ffffff);
    }

    static int height(int measured, int available) {
        return Math.max(0, Math.min(measured, available));
    }

    static boolean stack(int available, int widest, int padding, int gap) {
        return 2 * (widest + padding * 2) + gap > available;
    }

    static int sampleScale(NexogramDesign value, boolean renderEffect) {
        if (value.level(Level.BLUR) == 0) return 0;
        return renderEffect ? 4 : Math.max(2, Math.round(value.blur(6f)));
    }

    static boolean showSize(long bytes) { return bytes > 0; }
}
