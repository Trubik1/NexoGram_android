package com.radolyn.ayugram.nexogram;

/**
 * Pure HSV-to-RGB color wheel math for the QR background & foreground palette.
 * Zero Android dependencies; covered by NexogramQrColorTest.
 */
public final class NexogramQrColorLogic {

    private NexogramQrColorLogic() {
    }

    public static int hsvToRgb(float hueDeg, float sat, float val) {
        float h = ((hueDeg % 360f) + 360f) % 360f;
        float s = Math.max(0f, Math.min(1f, sat));
        float v = Math.max(0f, Math.min(1f, val));

        float c = v * s;
        float x = c * (1f - Math.abs((h / 60f) % 2f - 1f));
        float m = v - c;

        float r1, g1, b1;
        if (h < 60f) {
            r1 = c; g1 = x; b1 = 0f;
        } else if (h < 120f) {
            r1 = x; g1 = c; b1 = 0f;
        } else if (h < 180f) {
            r1 = 0f; g1 = c; b1 = x;
        } else if (h < 240f) {
            r1 = 0f; g1 = x; b1 = c;
        } else if (h < 300f) {
            r1 = x; g1 = 0f; b1 = c;
        } else {
            r1 = c; g1 = 0f; b1 = x;
        }
        int r = Math.round((r1 + m) * 255f);
        int g = Math.round((g1 + m) * 255f);
        int b = Math.round((b1 + m) * 255f);
        return 0xFF000000 | (r << 16) | (g << 8) | b;
    }

    public static int[] computeWheelPalette(float hueDeg, float sat, float brightness) {
        float b = Math.max(0.25f, Math.min(1f, brightness));
        float s = Math.max(0.10f, Math.min(1f, sat));
        int center = hsvToRgb(hueDeg, s, b);
        int edge = hsvToRgb((hueDeg + 18f) % 360f, Math.min(1f, s + 0.08f), Math.max(0.18f, b * 0.72f));
        int qr = hsvToRgb(hueDeg, Math.min(1f, s + 0.06f), Math.max(0.22f, b * 0.65f));
        return new int[]{center, edge, qr};
    }
}
