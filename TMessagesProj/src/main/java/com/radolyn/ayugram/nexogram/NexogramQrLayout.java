package com.radolyn.ayugram.nexogram;

/** Dimensions in dp after sheet insets. Keep all six logo tiles in complete rows. */
public final class NexogramQrLayout {
    private NexogramQrLayout() {}

    public static int columns(int width, float fontScale, boolean logos) {
        float minimum = (logos ? 106 : 96) * Math.max(1f, fontScale);
        return Math.max(2, Math.min(logos ? 3 : 5, (int) (width / minimum)));
    }

    public static boolean compact(int height, float fontScale) {
        return height < 400f * Math.max(1f, fontScale);
    }

    public static boolean needsPlaceholder(boolean hasSymbol, boolean loaded) {
        return hasSymbol && !loaded;
    }
}
