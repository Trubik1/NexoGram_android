package com.radolyn.ayugram.nexogram;

/** Stable keys are used in settings, independently of resource ids and picker order. */
public enum NexogramQrStyle {
    LAUNCH("launch", "Launch", 50),
    COMPASS("compass", "Compass", 68),
    ECHO("echo", "Echo", 76),
    ORBIT("orbit", "Orbit", 98),
    FOLD("fold", "Fold", 87),
    CONSTELLATION("constellation", "Constellation", 118);

    public final String key;
    public final String title;
    private final int poster;

    NexogramQrStyle(String key, String title, int poster) {
        this.key = key;
        this.title = title;
        this.poster = poster;
    }

    public static NexogramQrStyle fromKey(String key) {
        for (NexogramQrStyle style : values()) {
            if (style.key.equals(key)) return style;
        }
        return ORBIT;
    }

    public int frame(int frameCount) {
        return Math.max(0, Math.min(frameCount - 1, poster));
    }

    /** Leaves a white moat inside the QR writer's existing exclusion, including during transitions. */
    public static float halfSize(float reservedSide) {
        return Math.max(0, reservedSide) * 0.47f;
    }
}
