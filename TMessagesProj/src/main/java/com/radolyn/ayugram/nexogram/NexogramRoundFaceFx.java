package com.radolyn.ayugram.nexogram;

/**
 * Pure Java definitions and temporal face-oval tracking math for real-time
 * round video face effects (pixelate, blur, skin smooth, and big-face meme).
 */
public final class NexogramRoundFaceFx {

    public static final int MODE_OFF = 0;
    public static final int MODE_PIXELATE = 1;
    public static final int MODE_BLUR = 2;
    public static final int MODE_SMOOTH = 3;
    public static final int MODE_BIG_FACE = 4;

    public static final int MODE_COUNT = 5;

    /** Default display order matching the compact preview strip. */
    public static final int[] STRIP_ORDER = new int[] {
            MODE_OFF,
            MODE_SMOOTH,
            MODE_PIXELATE,
            MODE_BIG_FACE,
            MODE_BLUR
    };

    private static final String[] MODE_NAMES = new String[] {
            "Без эффекта",
            "Пикселизация лица",
            "Блюр лица",
            "Ретушь кожи",
            "Мем-маска (большое лицо)"
    };

    public static final float DEFAULT_CX = 0.50f;
    public static final float DEFAULT_CY = 0.48f;
    public static final float DEFAULT_RX = 0.24f;
    public static final float DEFAULT_RY = 0.30f;

    /** Keep the last detected face oval alive for this long across brief misses. */
    public static final long HOLD_TIMEOUT_MS = 260L;

    /** Exponential smoothing factor for position/size updates (0..1). */
    public static final float SMOOTH_ALPHA = 0.55f;

    private NexogramRoundFaceFx() {
    }

    public static int normalizeMode(int mode) {
        if (mode < MODE_OFF || mode >= MODE_COUNT) {
            return MODE_OFF;
        }
        return mode;
    }

    public static boolean isEnabled(int mode) {
        return normalizeMode(mode) != MODE_OFF;
    }

    public static String modeName(int mode) {
        return MODE_NAMES[normalizeMode(mode)];
    }

    /** glReadPixels starts at the bottom. Bitmap.setPixels accepts explicit, opaque ARGB ints. */
    public static void rgbaToArgb(byte[] rgba, int width, int height, int[] pixels) {
        if (width <= 0 || height <= 0 || width > Math.min(rgba.length / 4, pixels.length) / height) {
            throw new IllegalArgumentException("Invalid RGBA dimensions");
        }
        for (int y = 0, dst = 0; y < height; y++) {
            int src = (height - 1 - y) * width * 4;
            for (int x = 0; x < width; x++, src += 4) {
                pixels[dst++] = 0xff000000 | ((rgba[src] & 255) << 16)
                        | ((rgba[src + 1] & 255) << 8) | (rgba[src + 2] & 255);
            }
        }
    }

    /** Local picture deltas -> OES texture deltas. Translation cancels, including front-camera mirroring. */
    public static void textureBasis(float[] m, float x0, float y0, float x1, float y1, float x2, float y2, float[] out) {
        float dx = x1 - x0, dy = y1 - y0, ex = x2 - x0, ey = y2 - y0;
        out[0] = m[0] * dx + m[4] * dy;
        out[1] = m[1] * dx + m[5] * dy;
        out[2] = m[0] * ex + m[4] * ey;
        out[3] = m[1] * ex + m[5] * ey;
    }

    /** Permit a partially clipped face, never turn a malformed box into a mask in a corner. */
    public static boolean validBox(float left, float top, float width, float height, float side) {
        float cx = left + .5f * width, cy = top + .5f * height;
        return side > 0 && width >= side * .08f && height >= side * .08f
                && width <= side * 1.5f && height <= side * 1.5f
                && cx >= 0 && cx <= side && cy >= 0 && cy <= side;
    }

    /**
     * Converts a normalized top-left image-space face bounding box (Android Bitmap coordinates)
     * into a normalized bottom-left OpenGL UV oval {@code [cx, cy, rx, ry]}.
     *
     * @param left   left edge in pixels
     * @param top    top edge in pixels
     * @param width  box width in pixels
     * @param height box height in pixels
     * @param imgW   source bitmap width in pixels
     * @param imgH   source bitmap height in pixels
     * @param out    output array of length >= 4 receiving {@code cx, cy, rx, ry}
     */
    public static void boxToGlOval(
            float left, float top, float width, float height,
            float imgW, float imgH,
            float[] out
    ) {
        if (imgW <= 0f || imgH <= 0f || width <= 0f || height <= 0f) {
            out[0] = DEFAULT_CX;
            out[1] = DEFAULT_CY;
            out[2] = DEFAULT_RX;
            out[3] = DEFAULT_RY;
            return;
        }
        float cx = clamp((left + width * 0.5f) / imgW, 0.08f, 0.92f);
        // Flip Y: Bitmap Y=0 is top, OpenGL texture UV Y=0 is bottom.
        float cyBitmap = (top + height * 0.5f) / imgH;
        float cy = clamp(1f - cyBitmap, 0.08f, 0.92f);
        // Slight padding so hair/forehead/chin are covered cleanly.
        float rx = clamp((width * 0.5f / imgW) * 1.18f, 0.10f, 0.48f);
        float ry = clamp((height * 0.5f / imgH) * 1.24f, 0.12f, 0.48f);
        out[0] = cx;
        out[1] = cy;
        out[2] = rx;
        out[3] = ry;
    }

    /**
     * Thread-safe smoother storing the latest tracked face oval in OpenGL UV space.
     * Callers must skip rendering when sample() returns false. Never paint a fallback oval.
     */
    public static final class FaceTracker {
        private float cx = DEFAULT_CX;
        private float cy = DEFAULT_CY;
        private float rx = DEFAULT_RX;
        private float ry = DEFAULT_RY;
        private float targetCx = DEFAULT_CX;
        private float targetCy = DEFAULT_CY;
        private float targetRx = DEFAULT_RX;
        private float targetRy = DEFAULT_RY;
        private boolean hasEverDetected;
        private long lastDetectedMs;

        public synchronized void updateDetection(float newCx, float newCy, float newRx, float newRy, long nowMs) {
            if (hasEverDetected && nowMs < lastDetectedMs) return;
            if (!(newCx >= 0f && newCx <= 1f && newCy >= 0f && newCy <= 1f
                    && newRx > 0 && newRx <= 1f && newRy > 0 && newRy <= 1f)) return;
            targetCx = clamp(newCx, 0.08f, 0.92f);
            targetCy = clamp(newCy, 0.08f, 0.92f);
            targetRx = clamp(newRx, 0.10f, 0.48f);
            targetRy = clamp(newRy, 0.12f, 0.48f);
            if (!hasEverDetected || nowMs - lastDetectedMs > HOLD_TIMEOUT_MS) {
                cx = targetCx;
                cy = targetCy;
                rx = targetRx;
                ry = targetRy;
                hasEverDetected = true;
            }
            lastDetectedMs = nowMs;
        }

        public synchronized void reset() {
            cx = targetCx = DEFAULT_CX;
            cy = targetCy = DEFAULT_CY;
            rx = targetRx = DEFAULT_RX;
            ry = targetRy = DEFAULT_RY;
            hasEverDetected = false;
            lastDetectedMs = 0L;
        }

        /**
         * Reads smoothed oval parameters into {@code out} ({@code [cx, cy, rx, ry]})
         * and returns {@code true} if backed by a live/held face detection (or
         * {@code false} if using the centered fallback oval).
         */
        public synchronized boolean sample(long nowMs, float[] out) {
            final boolean live = hasEverDetected && nowMs >= lastDetectedMs && nowMs - lastDetectedMs <= HOLD_TIMEOUT_MS;
            if (live) {
                cx += (targetCx - cx) * SMOOTH_ALPHA;
                cy += (targetCy - cy) * SMOOTH_ALPHA;
                rx += (targetRx - rx) * SMOOTH_ALPHA;
                ry += (targetRy - ry) * SMOOTH_ALPHA;
            } else {
                // Gently relax back toward default portrait center when face disappears.
                cx += (DEFAULT_CX - cx) * (SMOOTH_ALPHA * 0.25f);
                cy += (DEFAULT_CY - cy) * (SMOOTH_ALPHA * 0.25f);
                rx += (DEFAULT_RX - rx) * (SMOOTH_ALPHA * 0.25f);
                ry += (DEFAULT_RY - ry) * (SMOOTH_ALPHA * 0.25f);
            }
            out[0] = cx;
            out[1] = cy;
            out[2] = rx;
            out[3] = ry;
            return live;
        }
    }

    private static float clamp(float value, float min, float max) {
        return Math.max(min, Math.min(max, value));
    }
}
