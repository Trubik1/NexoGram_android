package com.radolyn.ayugram.nexogram;

import android.graphics.Color;

/**
 * Pure preset & color utilities for round video screen flash colors in InstantCameraView2.
 * Zero Android framework dependencies beyond android.graphics.Color-compatible bit math.
 */
public final class NexogramRoundVideoFlash {

    public static final int DEFAULT_COLOR = 0xFFFFF9ED;

    public static final int[] PRESET_COLORS = new int[]{
            0xFFFFF9ED, // Warm white (default Telegram)
            0xFFFFFFFF, // Pure white
            0xFFFFDEC7, // Soft peach
            0xFFFFD6E7, // Soft pink
            0xFFE7DAFF, // Lavender
            0xFFCFEAFF, // Cool ice blue
            0xFFCFFFE9, // Mint
            0xFFFFEAB0  // Sunset gold
    };

    public static final String[] PRESET_NAMES = new String[]{
            "Тёплый",
            "Белый",
            "Персик",
            "Розовый",
            "Лаванда",
            "Холодный",
            "Мята",
            "Закат"
    };

    private NexogramRoundVideoFlash() {}

    /** Always returns an opaque ARGB color (alpha = 0xFF). */
    public static int normalizeColor(int argb) {
        if (argb == 0) return DEFAULT_COLOR;
        return argb | 0xFF000000;
    }

    public static int presetCount() {
        return PRESET_COLORS.length;
    }

    public static int presetColor(int index) {
        if (index < 0 || index >= PRESET_COLORS.length) return DEFAULT_COLOR;
        return PRESET_COLORS[index];
    }

    public static String presetName(int index) {
        if (index < 0 || index >= PRESET_NAMES.length) return PRESET_NAMES[0];
        return PRESET_NAMES[index];
    }

    public static int indexOf(int argb) {
        int normalized = normalizeColor(argb);
        for (int i = 0; i < PRESET_COLORS.length; i++) {
            if (PRESET_COLORS[i] == normalized) return i;
        }
        return -1;
    }

    /** Slightly brightened top color for the flash intensity slider gradient. */
    public static int sliderTopColor(int argb) {
        int c = normalizeColor(argb);
        int r = Math.min(255, ((c >> 16) & 0xFF) + Math.round((255 - ((c >> 16) & 0xFF)) * 0.45f));
        int g = Math.min(255, ((c >> 8) & 0xFF) + Math.round((255 - ((c >> 8) & 0xFF)) * 0.45f));
        int b = Math.min(255, (c & 0xFF) + Math.round((255 - (c & 0xFF)) * 0.45f));
        return (0xF5 << 24) | (r << 16) | (g << 8) | b;
    }

    /** Slightly richer bottom color for the flash intensity slider gradient. */
    public static int sliderBottomColor(int argb) {
        int c = normalizeColor(argb);
        return (0xF5 << 24) | (c & 0x00FFFFFF);
    }

    /** Centered 1:1 crop calculation for converting a rectangular gallery video into a round note. */
    public static final class SquareCrop {
        public final float cropPw;
        public final float cropPh;

        public SquareCrop(float cropPw, float cropPh) {
            this.cropPw = cropPw;
            this.cropPh = cropPh;
        }
    }

    public static SquareCrop computeCenterSquareCrop(int width, int height) {
        if (width <= 0 || height <= 0 || width == height) {
            return new SquareCrop(1f, 1f);
        }
        if (width > height) {
            return new SquareCrop(height / (float) width, 1f);
        }
        return new SquareCrop(1f, width / (float) height);
    }

    /** Clamps gallery video duration to Telegram's 60-second round note limit. */
    public static long clampRoundDurationMs(long durationMs) {
        if (durationMs <= 0L) return 60_000L;
        return Math.min(durationMs, 60_000L);
    }

    public static int labelIndexOrDefault(int argb) {
        int idx = indexOf(argb);
        return idx >= 0 ? idx : 0;
    }

    /** Returns display name for either a preset or a custom hex color. */
    public static String displayName(int argb) {
        int idx = indexOf(argb);
        if (idx >= 0) return PRESET_NAMES[idx];
        return String.format(java.util.Locale.ROOT, "#%06X", normalizeColor(argb) & 0xFFFFFF);
    }
}
