package com.radolyn.ayugram.nexogram;

import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.ColorFilter;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.drawable.Drawable;
import android.os.SystemClock;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.graphics.ColorUtils;

import org.telegram.messenger.AndroidUtilities;

/**
 * Animated hooded-figure icon for Nexogram Ghost Mode.
 * Smoothly animates between open/inactive outline and active hooded stealth state.
 */
public class NexogramGhostDrawable extends Drawable {

    private final Paint hoodPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint hoodFillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint eyePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path hoodPath = new Path();
    private final Path innerFacePath = new Path();
    private final RectF ovalTmp = new RectF();

    private int baseColor = 0xFFFFFFFF;
    private int activeColor = 0xFF2EE59D;
    public static String description(boolean enabled) {
        return NexogramGhostMotion.description(enabled);
    }

    private float progress = 0f;
    private float target = 0f;
    private long lastFrameMs = 0L;

    public NexogramGhostDrawable() {
        hoodPaint.setStyle(Paint.Style.STROKE);
        hoodPaint.setStrokeCap(Paint.Cap.ROUND);
        hoodPaint.setStrokeJoin(Paint.Join.ROUND);

        hoodFillPaint.setStyle(Paint.Style.FILL);
        eyePaint.setStyle(Paint.Style.FILL);
    }

    public void setColors(int inactiveColor, int activeColor) {
        this.baseColor = inactiveColor;
        this.activeColor = activeColor;
        invalidateSelf();
    }

    public void setEnabledState(boolean enabled, boolean animated) {
        if (animated && target == (enabled ? 1f : 0f)) return;
        this.target = enabled ? 1f : 0f;
        if (!animated) {
            this.progress = this.target;
        }
        lastFrameMs = SystemClock.uptimeMillis();
        invalidateSelf();
    }

    @Override
    public int getIntrinsicWidth() {
        return AndroidUtilities.dp(24);
    }

    @Override
    public int getIntrinsicHeight() {
        return AndroidUtilities.dp(24);
    }

    @Override
    public void draw(@NonNull Canvas canvas) {
        long now = SystemClock.uptimeMillis();
        if (progress != target) {
            float dt = lastFrameMs == 0L ? 0.016f : Math.min(0.05f, (now - lastFrameMs) / 1000f);
            lastFrameMs = now;
            float speed = 5.5f;
            if (progress < target) {
                progress = Math.min(target, progress + dt * speed);
            } else {
                progress = Math.max(target, progress - dt * speed);
            }
            invalidateSelf();
        } else {
            lastFrameMs = now;
        }

        // Smooth cubic ease
        float t = progress < 0.5f
                ? 4f * progress * progress * progress
                : 1f - (float) Math.pow(-2f * progress + 2f, 3f) / 2f;

        Rect b = getBounds();
        float w = b.width();
        float h = b.height();
        if (w <= 0f || h <= 0f) return;

        float cx = b.exactCenterX();
        float cy = b.exactCenterY();
        float s = Math.min(w, h) / 24f;

        ColorFilter tint = t == 0f ? baseColorFilter : null;
        hoodPaint.setColorFilter(tint);
        eyePaint.setColorFilter(tint);
        int strokeColor = ColorUtils.blendARGB(baseColor, activeColor, t);
        hoodPaint.setColor(strokeColor);
        hoodPaint.setStrokeWidth(1.85f * s);

        // Outer hood silhouette (pointed top + draped shoulders)
        hoodPath.reset();
        hoodPath.moveTo(cx, cy - 9.2f * s);
        hoodPath.cubicTo(cx + 5.6f * s, cy - 8.4f * s, cx + 8.2f * s, cy - 3.6f * s, cx + 8.6f * s, cy + 3.2f * s);
        hoodPath.cubicTo(cx + 8.8f * s, cy + 6.4f * s, cx + 6.2f * s, cy + 8.6f * s, cx + 3.4f * s, cy + 8.6f * s);
        hoodPath.lineTo(cx - 3.4f * s, cy + 8.6f * s);
        hoodPath.cubicTo(cx - 6.2f * s, cy + 8.6f * s, cx - 8.8f * s, cy + 6.4f * s, cx - 8.6f * s, cy + 3.2f * s);
        hoodPath.cubicTo(cx - 8.2f * s, cy - 3.6f * s, cx - 5.6f * s, cy - 8.4f * s, cx, cy - 9.2f * s);
        hoodPath.close();

        // Subtle filled hood + active halo when ghost mode is active
        if (t > 0.02f) {
            hoodFillPaint.setColor(ColorUtils.setAlphaComponent(activeColor, (int) (255 * t)));
            canvas.drawPath(hoodPath, hoodFillPaint);
        }
        canvas.drawPath(hoodPath, hoodPaint);

        // Inner hood shadow opening (drops slightly lower when active = deeper stealth)
        float hoodDrop = t * 1.15f * s;
        innerFacePath.reset();
        innerFacePath.moveTo(cx, cy - 4.4f * s + hoodDrop);
        innerFacePath.cubicTo(cx + 3.6f * s, cy - 4.2f * s + hoodDrop, cx + 4.8f * s, cy - 1.2f * s + hoodDrop, cx + 4.4f * s, cy + 2.4f * s);
        innerFacePath.cubicTo(cx + 3.8f * s, cy + 5.0f * s, cx + 1.8f * s, cy + 6.0f * s, cx, cy + 6.0f * s);
        innerFacePath.cubicTo(cx - 1.8f * s, cy + 6.0f * s, cx - 3.8f * s, cy + 5.0f * s, cx - 4.4f * s, cy + 2.4f * s);
        innerFacePath.cubicTo(cx - 4.8f * s, cy - 1.2f * s + hoodDrop, cx - 3.6f * s, cy - 4.2f * s + hoodDrop, cx, cy - 4.4f * s + hoodDrop);
        innerFacePath.close();

        if (t > 0.02f) {
            hoodFillPaint.setColor(ColorUtils.setAlphaComponent(Color.BLACK, (int) (245 * t)));
            canvas.drawPath(innerFacePath, hoodFillPaint);
        }
        hoodPaint.setStrokeWidth(1.35f * s);
        hoodPaint.setColor(ColorUtils.blendARGB(baseColor, 0xFF082A24, t));
        canvas.drawPath(innerFacePath, hoodPaint);

        // Expressive eyes under the hood (calm dots -> sharp glowing stealth slits)
        float eyeY = cy + 0.6f * s + hoodDrop * 0.45f;
        float eyeDx = 1.85f * s;
        float eyeW = (1.05f + 0.35f * t) * s;
        float eyeH = (1.05f - 0.35f * t) * s;
        eyePaint.setColor(ColorUtils.blendARGB(baseColor, activeColor, Math.min(1f, t * 1.2f)));

        ovalTmp.set(cx - eyeDx - eyeW, eyeY - eyeH, cx - eyeDx + eyeW, eyeY + eyeH);
        canvas.drawOval(ovalTmp, eyePaint);
        ovalTmp.set(cx + eyeDx - eyeW, eyeY - eyeH, cx + eyeDx + eyeW, eyeY + eyeH);
        canvas.drawOval(ovalTmp, eyePaint);

        if (t > 0f) {
            canvas.save();
            canvas.translate(cx + 6.7f * s, cy + 6.7f * s);
            canvas.scale(s * t, s * t);
            eyePaint.setColor(0xFF082A24);
            canvas.drawCircle(0, 0, 5f, eyePaint);
            hoodPaint.setColor(Color.WHITE);
            hoodPaint.setStrokeWidth(1.65f);
            canvas.drawLine(-2.4f, 0, -0.75f, 1.65f, hoodPaint);
            canvas.drawLine(-0.75f, 1.65f, 2.55f, -1.75f, hoodPaint);
            canvas.restore();
        }
    }

    @Override
    public void setAlpha(int alpha) {
        hoodPaint.setAlpha(alpha);
        hoodFillPaint.setAlpha(alpha);
        eyePaint.setAlpha(alpha);
        invalidateSelf();
    }

    @Override
    public void setColorFilter(@Nullable ColorFilter colorFilter) {
        // The toolbar tint would also recolor the check and its dark backing.
        baseColorFilter = colorFilter;
        invalidateSelf();
    }

    private ColorFilter baseColorFilter;

    @Override
    public int getOpacity() {
        return PixelFormat.TRANSLUCENT;
    }
}
