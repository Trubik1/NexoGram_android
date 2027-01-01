package com.radolyn.ayugram.nexogram;

public final class NexogramScrollMetrics {
    private NexogramScrollMetrics() {}

    public static int length(int track, int extent, int range, int min) {
        if (track <= 0 || extent <= 0 || range <= extent) return 0;
        return Math.min(track, Math.max(min, Math.round(track * (extent / (float) range))));
    }

    public static int position(int track, int thumb, int offset, int extent, int range) {
        if (track <= thumb || range <= extent) return 0;
        float progress = Math.max(0, Math.min(1, offset / (float) (range - extent)));
        return Math.round((track - thumb) * progress);
    }

    public static float opacity(long idleMs) {
        return Math.max(0, Math.min(1, (920 - idleMs) / 260f));
    }
}
