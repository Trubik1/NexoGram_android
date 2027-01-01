package com.radolyn.ayugram.nexogram;

import android.content.SharedPreferences;
import android.graphics.Path;

import org.telegram.utils.roundvideo.RoundVideoShapes;

/**
 * Recorder defaults for Telegram 13.5.0. IDs and polar profiles are the recorder's own,
 * including its heart margin and rounded corners. Never change a shared profile in place.
 * Selecting a default must not alter received videos or a recorded shape timeline.
 */
public final class NexogramRoundVideoShape {
    private NexogramRoundVideoShape() {}

    public static final String KEY = "vm_last_shape";
    public static final int SAMPLES = RoundVideoShapes.SAMPLES;

    /** Picker order is deliberately different from the wire / SharedPreferences order. */
    public enum RoundVideoShape {
        CIRCLE(RoundVideoShapes.CIRCLE),
        SQUIRCLE(RoundVideoShapes.SQUIRCLE),
        HEART(RoundVideoShapes.HEART),
        HEXAGON(RoundVideoShapes.HEXAGON);

        public final int id;

        RoundVideoShape(int id) {
            this.id = id;
        }
    }

    public static RoundVideoShape normalize(int id) {
        switch (id) {
            case RoundVideoShapes.HEART: return RoundVideoShape.HEART;
            case RoundVideoShapes.HEXAGON: return RoundVideoShape.HEXAGON;
            case RoundVideoShapes.SQUIRCLE: return RoundVideoShape.SQUIRCLE;
            default: return RoundVideoShape.CIRCLE;
        }
    }

    public static RoundVideoShape read(SharedPreferences preferences) {
        if (preferences != null) {
            try {
                return normalize(preferences.getInt(KEY, RoundVideoShapes.CIRCLE));
            } catch (ClassCastException ignored) {
                // Older local builds may have stored a non-integer value.
            }
        }
        return RoundVideoShape.CIRCLE;
    }

    public static void save(SharedPreferences preferences, int id) {
        preferences.edit().putInt(KEY, normalize(id).id).apply();
    }

    /** Respect the native secret-chat and server capability gate without losing the preference. */
    public static int recordingId(SharedPreferences preferences, boolean plainRound) {
        return plainRound ? RoundVideoShapes.CIRCLE : read(preferences).id;
    }

    private static float[] profile(RoundVideoShape shape) {
        return RoundVideoShapes.profile(shape == null ? RoundVideoShapes.CIRCLE : shape.id);
    }

    /** Caller-owned working copy for interrupted preview transitions. */
    static float[] radii(RoundVideoShape shape) {
        return profile(shape).clone();
    }

    static void interpolate(float[] from, RoundVideoShape to, float progress, float[] out) {
        if (from.length != SAMPLES || out.length != SAMPLES) {
            throw new IllegalArgumentException("Expected one radius per Telegram sample");
        }
        final float t = !(progress > 0) ? 0f : Math.min(progress, 1f);
        final float[] target = profile(to);
        for (int i = 0; i < SAMPLES; i++) {
            out[i] = t == 1f ? target[i] : from[i] + (target[i] - from[i]) * t;
        }
    }

    private static boolean valid(float cx, float cy, float radius) {
        // Also reject inputs for which the midpoint calculation in outline() would overflow.
        final float limit = Float.MAX_VALUE / 2f - radius;
        return radius > 0f && Math.abs(cx) <= limit && Math.abs(cy) <= limit;
    }

    /** Control polygon in Android coordinates, clockwise from the rightmost ray.
     * Each pair is one absolute x,y. The closing edge is implicit. No Android calls. */
    public static float[] contour(RoundVideoShape shape, float cx, float cy, float radius) {
        if (!valid(cx, cy, radius)) return new float[0];
        final float[] points = new float[SAMPLES * 2];
        final float[] radii = profile(shape);
        for (int i = 0; i < SAMPLES; i++) {
            points[2 * i] = cx + RoundVideoShapes.cos(i) * radii[i] * radius;
            points[2 * i + 1] = cy + RoundVideoShapes.sin(i) * radii[i] * radius;
        }
        return points;
    }

    /** Overwrites the caller's Path, so reusing one Path across cells cannot accumulate contours. */
    public static void buildPath(Path out, RoundVideoShape shape, float cx, float cy, float radius) {
        outline(out, profile(shape), cx, cy, radius);
    }

    static void outline(Path out, float[] radii, float cx, float cy, float radius) {
        if (!valid(cx, cy, radius)) {
            out.rewind();
            return;
        }
        RoundVideoShapes.outline(out, radii, cx, cy, radius);
    }
}
