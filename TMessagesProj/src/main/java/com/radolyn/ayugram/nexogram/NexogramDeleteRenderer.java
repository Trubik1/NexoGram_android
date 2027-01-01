package com.radolyn.ayugram.nexogram;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;

/** The live chat and the settings sample use exactly the same geometry and clock. */
final class NexogramDeleteRenderer {
    private final NexogramDeleteMotion mesh = new NexogramDeleteMotion();
    private final Paint image = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private final Paint light = new Paint(Paint.ANTI_ALIAS_FLAG);

    void draw(Canvas canvas, Bitmap bitmap, int style, float t, float x, float y,
              float w, float h, float density, boolean mirror) {
        if (t >= 1 || w <= 0 || h <= 0) return;
        mesh.frame(style, t, x, y, w, h, mirror);
        image.setAlpha(Math.round(255 * mesh.opacity));
        canvas.drawBitmapMesh(bitmap, NexogramDeleteMotion.COLS, NexogramDeleteMotion.ROWS,
                mesh.vertices, 0, mesh.colors, 0, image);
        if (style == NexogramDeleteMotion.CRT) {
            float pulse = NexogramDeleteMotion.ease((t - .31f) / .2f)
                    * (1 - NexogramDeleteMotion.ease((t - .81f) / .19f));
            float cx = x + w / 2, cy = y + h / 2;
            float radius = Math.max(density, h * .008f);
            float half = w * .5f * (1 - NexogramDeleteMotion.ease((t - .45f) / .45f));
            light.setColor(0xffffffff);
            light.setStrokeCap(Paint.Cap.ROUND);
            light.setAlpha(Math.round(48 * pulse));
            light.setStrokeWidth(radius * 5);
            canvas.drawLine(cx - half, cy, cx + half, cy, light);
            light.setAlpha(Math.round(255 * pulse));
            light.setStrokeWidth(radius * 1.5f);
            canvas.drawLine(cx - half, cy, cx + half, cy, light);
            canvas.drawCircle(cx, cy, radius * 2 * pulse, light);
        }
    }
}
