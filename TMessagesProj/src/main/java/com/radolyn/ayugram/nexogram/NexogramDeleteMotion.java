package com.radolyn.ayugram.nexogram;

/** Deforms a regular mesh in units of the visible bubble, independent of screen density. */
final class NexogramDeleteMotion {
    static final int DROP = 6, FOLD = 7, VORTEX = 8, SURF = 9, CRT = 10;
    static final int COLS = 36, ROWS = 20;
    static final int COUNT = (COLS + 1) * (ROWS + 1);

    static boolean supports(int id) { return id >= DROP && id <= CRT; }

    static int speed(int percent) {
        return percent == 75 || percent == 125 || percent == 150 ? percent : 100;
    }

    static int duration(int id, int percent) {
        return Math.round(duration(id) * 100f / speed(percent));
    }

    static int loopDuration(int duration) {
        return 530 + duration + 320;
    }

    static float previewTime(float progress, int duration) {
        if (duration <= 0) return 0f;
        return Math.max(0, Math.min(1, (progress * loopDuration(duration) - 530) / duration));
    }

    static int duration(int id) {
        switch (id) {
            case 1: return 920;
            case 2: return 780;
            case 3: return 660;
            case 4: return 740;
            case 5: return 880;
            case DROP: return 540;
            case FOLD: return 620;
            case VORTEX: return 690;
            case SURF: return 680;
            case CRT: return 490;
            default: return 0;
        }
    }

    static float ease(float x) {
        x = Math.max(0, Math.min(1, x));
        return x * x * (3 - 2 * x);
    }

    final float[] vertices = new float[COUNT * 2];
    final int[] colors = new int[COUNT];
    float opacity;

    void frame(int id, float t, float left, float top, float width, float height, boolean mirror) {
        opacity = 1 - ease((t - .72f) / .28f);
        float p = ease(t);
        float aspect = Math.max(.45f, Math.min(3f, width / height));
        int i = 0;
        for (int row = 0; row <= ROWS; row++) {
            float v = row / (float) ROWS;
            for (int col = 0; col <= COLS; col++, i++) {
                // Mirror the displacement field only, never the source text.
                float u = (mirror ? COLS - col : col) / (float) COLS;
                float x = u - .5f, y = v - .5f;
                float shade = 1, alpha = 1;
                switch (id) {
                    case DROP: {
                        float a = ease((t - .26f * (1 - u)) / .74f);
                        x += (.46f - x) * a;
                        y = y * (1 - a) + .47f * a - .26f * (float) Math.sin(Math.PI * a);
                        break;
                    }
                    case FOLD: {
                        float ridge = Math.abs(col % 6 - 3) / 3f;
                        float depth = (float) Math.sin(p * Math.PI) * .28f;
                        x *= 1 - p;
                        y *= (1 - .84f * p * p) * (1 + depth * (ridge - .5f));
                        shade -= .46f * (1 - ridge) * (float) Math.sin(Math.PI * p);
                        break;
                    }
                    case VORTEX: {
                        float r = (float) Math.hypot(x, y);
                        float a = ease((t - .28f * r) / .8f);
                        float angle = a * a * 4.4f;
                        float c = (float) Math.cos(angle), s = (float) Math.sin(angle);
                        float scale = 1 - a;
                        float dx = x * scale, dy = y * scale;
                        x = dx * c - dy * s / aspect;
                        y = dy * c + dx * s * aspect;
                        break;
                    }
                    case SURF: {
                        float a = ease((t - .58f * u) / .42f);
                        float crest = (float) Math.sin(a * Math.PI);
                        x += .04f * crest * (1 - v);
                        y = y * (1 - a) - .32f * crest + .48f * a;
                        alpha = 1 - ease((a - .38f) / .62f);
                        break;
                    }
                    case CRT: {
                        x *= 1 - ease((t - .45f) / .45f);
                        y *= 1 - .985f * ease(t / .49f);
                        break;
                    }
                }
                vertices[2 * i] = left + width * (.5f + (mirror ? -x : x));
                vertices[2 * i + 1] = top + height * (.5f + y);
                colors[i] = Math.round(alpha * 255) << 24 | Math.round(shade * 255) * 0x010101;
            }
        }
    }
}
