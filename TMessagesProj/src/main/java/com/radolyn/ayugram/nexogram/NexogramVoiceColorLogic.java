package com.radolyn.ayugram.nexogram;

import java.util.Locale;

/**
 * Pure color resolution and labeling logic for the Voice Record Circle,
 * Cancel button, and Live Dictation glow border.
 * Zero Android dependencies; covered by NexogramVoiceAndGiftTest.
 */
public final class NexogramVoiceColorLogic {

    public static final int COLOR_THEME_DEFAULT = 0;
    public static final int COLOR_VIOLET = 0xFFA855F7;
    public static final int COLOR_PINK = 0xFFEC4899;
    public static final int COLOR_EMERALD = 0xFF10B981;
    public static final int COLOR_GOLD = 0xFFF59E0B;
    public static final int COLOR_CRIMSON = 0xFFEF4444;
    public static final int COLOR_SKY = 0xFF38BDF8;

    private NexogramVoiceColorLogic() {
    }

    public static int resolveVoiceAccent(int customColor, int themeFallback) {
        if (customColor == 0) {
            return themeFallback;
        }
        return customColor | 0xFF000000;
    }

    public static String formatVoiceColorLabel(int color) {
        if (color == 0) return "По теме Telegram";
        int rgb = color | 0xFF000000;
        if (rgb == COLOR_VIOLET) return "Фиолетовый";
        if (rgb == COLOR_PINK) return "Розовый";
        if (rgb == COLOR_EMERALD) return "Изумрудный";
        if (rgb == COLOR_GOLD) return "Золотой";
        if (rgb == COLOR_CRIMSON) return "Красный";
        if (rgb == COLOR_SKY) return "Голубой";
        return String.format(Locale.US, "Свой (#%06X)", (rgb & 0x00FFFFFF));
    }
}
