package com.radolyn.ayugram.nexogram;

import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PathMeasure;
import android.graphics.RectF;

/**
 * Helper for square/rounded-corner round video rendering (revealing hidden corners).
 */
public final class NexogramRoundVideoHelper {

    private static final Path CONTOUR_PATH = new Path();
    private static final Path SEGMENT_PATH = new Path();
    private static final PathMeasure PATH_MEASURE = new PathMeasure();

    private NexogramRoundVideoHelper() {
    }

    public static int getCornerRadius(int sizePx) {
        if (sizePx <= 0) return 0;
        if (NexogramConfig.isSquareRoundVideos()) {
            return Math.min(sizePx / 2, Math.max(1, Math.round(sizePx * 0.085f)));
        }
        return sizePx / 2;
    }

    public static float getCornerRadiusF(float sizePx) {
        if (sizePx <= 0f) return 0f;
        if (NexogramConfig.isSquareRoundVideos()) {
            return Math.min(sizePx / 2f, Math.max(1f, sizePx * 0.085f));
        }
        return sizePx / 2f;
    }

    private static void buildTopCenterRoundedRectPath(RectF r, float radius, Path out) {
        out.reset();
        float cx = r.centerX();
        float cr = Math.max(0f, Math.min(radius, Math.min(r.width(), r.height()) / 2f));
        out.moveTo(cx, r.top);
        out.lineTo(r.right - cr, r.top);
        if (cr > 0f) {
            out.arcTo(r.right - 2f * cr, r.top, r.right, r.top + 2f * cr, -90f, 90f, false);
        }
        out.lineTo(r.right, r.bottom - cr);
        if (cr > 0f) {
            out.arcTo(r.right - 2f * cr, r.bottom - 2f * cr, r.right, r.bottom, 0f, 90f, false);
        }
        out.lineTo(r.left + cr, r.bottom);
        if (cr > 0f) {
            out.arcTo(r.left, r.bottom - 2f * cr, r.left + 2f * cr, r.bottom, 90f, 90f, false);
        }
        out.lineTo(r.left, r.top + cr);
        if (cr > 0f) {
            out.arcTo(r.left, r.top, r.left + 2f * cr, r.top + 2f * cr, 180f, 90f, false);
        }
        out.close();
    }

    public static void drawProgress(Canvas canvas, RectF rect, float radius, float progress, Paint paint) {
        float p = Math.max(0f, Math.min(1f, progress));
        if (p <= 0f) return;
        if (!NexogramConfig.isSquareRoundVideos()) {
            canvas.drawArc(rect, -90f, 360f * p, false, paint);
            return;
        }
        buildTopCenterRoundedRectPath(rect, radius, CONTOUR_PATH);
        if (p >= 0.999f) {
            canvas.drawPath(CONTOUR_PATH, paint);
            return;
        }
        PATH_MEASURE.setPath(CONTOUR_PATH, false);
        float len = PATH_MEASURE.getLength();
        SEGMENT_PATH.reset();
        PATH_MEASURE.getSegment(0f, len * p, SEGMENT_PATH, true);
        canvas.drawPath(SEGMENT_PATH, paint);
    }

    public static void getProgressPoint(RectF rect, float radius, float progress, float[] outXY) {
        float p = Math.max(0f, Math.min(1f, progress));
        buildTopCenterRoundedRectPath(rect, radius, CONTOUR_PATH);
        PATH_MEASURE.setPath(CONTOUR_PATH, false);
        float len = PATH_MEASURE.getLength();
        PATH_MEASURE.getPosTan(len * p, outXY, null);
    }
}
