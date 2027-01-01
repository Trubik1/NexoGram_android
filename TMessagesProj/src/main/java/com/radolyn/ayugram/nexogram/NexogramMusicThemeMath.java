package com.radolyn.ayugram.nexogram;

/**
 * Pure vibrant/dominant color extractor for Nexogram "Music Theme" (#1431).
 * Works directly on ARGB pixel arrays so it is 100% unit-testable on the JVM.
 */
public final class NexogramMusicThemeMath {

    private static final int HUE_BUCKETS = 24;

    private NexogramMusicThemeMath() {}

    /** A temporary view of the studio snapshot. Explicit child slots keep their own colors. */
    static NexogramDesign forPlayback(NexogramDesign saved, int cover, boolean overrideStudio) {
        NexogramDesign.Slot accent = NexogramDesign.Slot.ACCENT;
        if (cover == 0 || (saved.has(accent) && !overrideStudio) || saved.raw(accent) == cover) return saved;
        return saved.withColor(accent, cover);
    }

    /**
     * Picks a tasteful, non-muddy accent color from sampled album art pixels.
     * Prefers saturated mid-tone hues, falling back to average color for monochrome covers.
     */
    public static int extractAccent(int[] pixels, int fallbackArgb) {
        if (pixels == null || pixels.length == 0) return fallbackArgb;

        float[] bucketWeight = new float[HUE_BUCKETS];
        float[] bucketR = new float[HUE_BUCKETS];
        float[] bucketG = new float[HUE_BUCKETS];
        float[] bucketB = new float[HUE_BUCKETS];

        long sumR = 0, sumG = 0, sumB = 0;
        int opaqueCount = 0;

        for (int argb : pixels) {
            int a = (argb >>> 24) & 0xFF;
            if (a < 128) continue;
            int r = (argb >>> 16) & 0xFF;
            int g = (argb >>> 8) & 0xFF;
            int b = argb & 0xFF;
            sumR += r;
            sumG += g;
            sumB += b;
            opaqueCount++;

            float rf = r / 255f;
            float gf = g / 255f;
            float bf = b / 255f;
            float max = Math.max(rf, Math.max(gf, bf));
            float min = Math.min(rf, Math.min(gf, bf));
            float delta = max - min;
            if (delta < 0.08f || max < 0.14f || min > 0.92f) continue;

            float sat = delta / max;
            float lum = (max + min) * 0.5f;
            float hue;
            if (max == rf) {
                hue = ((gf - bf) / delta) % 6f;
            } else if (max == gf) {
                hue = ((bf - rf) / delta) + 2f;
            } else {
                hue = ((rf - gf) / delta) + 4f;
            }
            hue *= 60f;
            if (hue < 0f) hue += 360f;

            int bucket = Math.min(HUE_BUCKETS - 1, (int) (hue / (360f / HUE_BUCKETS)));
            float midBonus = 1f - Math.abs(lum - 0.5f) * 1.4f;
            float weight = sat * sat * Math.max(0.2f, midBonus);
            bucketWeight[bucket] += weight;
            bucketR[bucket] += r * weight;
            bucketG[bucket] += g * weight;
            bucketB[bucket] += b * weight;
        }

        if (opaqueCount == 0) return fallbackArgb;

        int best = -1;
        float bestW = 0f;
        for (int i = 0; i < HUE_BUCKETS; i++) {
            if (bucketWeight[i] > bestW) {
                bestW = bucketWeight[i];
                best = i;
            }
        }

        int r, g, b;
        if (best >= 0 && bestW > 0.5f) {
            r = Math.round(bucketR[best] / bestW);
            g = Math.round(bucketG[best] / bestW);
            b = Math.round(bucketB[best] / bestW);
        } else {
            r = (int) (sumR / opaqueCount);
            g = (int) (sumG / opaqueCount);
            b = (int) (sumB / opaqueCount);
        }

        int color = 0xFF000000 | (clamp(r) << 16) | (clamp(g) << 8) | clamp(b);
        return balanceForUi(color);
    }

    /** Gently nudges extreme dark/bright colors into a legible mid-tone accent range. */
    public static int balanceForUi(int argb) {
        int r = (argb >>> 16) & 0xFF;
        int g = (argb >>> 8) & 0xFF;
        int b = argb & 0xFF;
        double lum = (0.2126 * r + 0.7152 * g + 0.0722 * b) / 255.0;
        if (lum < 0.22) {
            return NexogramDesign.blend(argb | 0xFF000000, 0xFFFFFFFF, (float) ((0.28 - lum) * 1.1));
        }
        if (lum > 0.80) {
            return NexogramDesign.blend(argb | 0xFF000000, 0xFF000000, (float) ((lum - 0.72) * 0.9));
        }
        return argb | 0xFF000000;
    }

    private static int clamp(int v) {
        return Math.max(0, Math.min(255, v));
    }
}
