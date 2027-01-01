package com.radolyn.ayugram.nexogram;

import static org.telegram.messenger.AndroidUtilities.dp;

import android.graphics.Canvas;
import android.graphics.Paint;
import android.os.SystemClock;
import android.view.View;

import org.telegram.messenger.LocaleController;

/** Also works when the native chat scrollbar is disabled for glass rendering. */
public final class NexogramScrollIndicator {
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private int lastOffset = Integer.MIN_VALUE, lastRange;
    private long changedAt, nextFade;

    public void draw(Canvas canvas, View view, NexogramDesign.Slot slot, int offset, int extent,
                     int range, int top, int bottom) {
        NexogramDesign design = NexogramConfig.getDesign();
        if (!design.has(slot)) return;
        boolean chat = slot == NexogramDesign.Slot.CHAT_SCROLL;
        int track = bottom - top;
        int thumb = NexogramScrollMetrics.length(track, extent, range, dp(chat ? 25 : 12));
        if (thumb == 0) {
            lastOffset = Integer.MIN_VALUE;
            return;
        }
        long now = SystemClock.uptimeMillis();
        if (offset != lastOffset || range != lastRange) {
            lastOffset = offset;
            lastRange = range;
            changedAt = now;
        }
        long idle = now - changedAt;
        float alpha = NexogramScrollMetrics.opacity(idle);
        if (alpha <= 0) return;
        if (idle >= 660) {
            view.postInvalidateOnAnimation();
        } else if (now >= nextFade) {
            // Coalesce the delayed invalidations from all frames of one fling.
            nextFade = changedAt + 660;
            view.postInvalidateDelayed(nextFade - now);
        }
        int y = top + NexogramScrollMetrics.position(track, thumb, offset, extent, range);
        int width = dp(chat ? 3 : 2);
        int x = LocaleController.isRTL ? dp(2) : view.getWidth() - dp(2) - width;
        paint.setColor(NexogramDesignUi.displayTone(design, slot));
        paint.setAlpha(Math.round(212 * alpha));
        canvas.drawRoundRect(x, y, x + width, y + thumb, width / 2f, width / 2f, paint);
    }
}
