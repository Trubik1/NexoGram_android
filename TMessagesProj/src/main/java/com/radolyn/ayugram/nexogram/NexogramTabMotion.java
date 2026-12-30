package com.radolyn.ayugram.nexogram;

/** Fraction is supplied by the display animator. DialogsActivity swaps the two lists at exactly 1. */
public final class NexogramTabMotion {
    private NexogramTabMotion() {}

    public static int duration(int from, int to) {
        long steps = Math.abs((long) to - from);
        return steps == 0 ? 0 : 220 + 20 * (int) Math.min(steps - 1, 4L);
    }

    public static float progress(float fraction) {
        if (fraction <= 0f) return 0f;
        if (fraction >= 1f) return 1f;
        float left = 1f - fraction;
        // Floating-point rounding can otherwise deliver an early terminal frame on a fast display.
        return Math.min(0.99999994f, 1f - left * left * left);
    }
}
