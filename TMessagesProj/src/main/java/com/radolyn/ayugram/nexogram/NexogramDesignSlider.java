package com.radolyn.ayugram.nexogram;

import static org.telegram.messenger.AndroidUtilities.dp;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Shader;
import android.widget.SeekBar;

import java.util.Arrays;

/** Keep platform touch, keyboard and accessibility handling. Draw the track without a drawable layer per stop. */
final class NexogramDesignSlider extends SeekBar {
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    private int[] gradient;
    private LinearGradient shader;
    private int thumb, surface;
    private boolean wasRtl;

    NexogramDesignSlider(Context context, String name, int maximum) {
        super(context);
        setMax(maximum);
        setContentDescription(name);
        setPadding(dp(13), 0, dp(13), 0);
        setMinimumHeight(dp(44));
        setBackground(null);
        setProgressDrawable(null);
        setThumb(null);
        setKeyProgressIncrement(1);
    }

    void colors(int value, int surface, int... stops) {
        thumb = value;
        this.surface = surface;
        if (!Arrays.equals(stops, gradient)) {
            gradient = stops;
            shader = null;
        }
        invalidate();
    }

    @Override protected void onSizeChanged(int w, int h, int oldw, int oldh) {
        super.onSizeChanged(w, h, oldw, oldh);
        shader = null;
    }

    @Override protected synchronized void onDraw(Canvas canvas) {
        boolean rtl = getLayoutDirection() == LAYOUT_DIRECTION_RTL;
        float start = getPaddingLeft();
        float end = getWidth() - getPaddingRight();
        if (end <= start) return;
        float y = getHeight() / 2f;
        float t = getProgress() / (float) Math.max(1, getMax());
        float x = start + (rtl ? 1f - t : t) * (end - start);
        boolean spectrum = gradient != null && gradient.length >= 2;
        float r = dp(spectrum ? 7 : 4);
        int color = spectrum ? thumb : NexogramDesign.readable(thumb, surface, 3.0);
        p.setColor(NexogramDesign.blend(surface, color, 0.18f));
        if (spectrum) {
            if (shader == null || wasRtl != rtl) {
                shader = new LinearGradient(rtl ? end : start, 0, rtl ? start : end, 0,
                        gradient, null, Shader.TileMode.CLAMP);
                wasRtl = rtl;
            }
            p.setShader(shader);
        }
        canvas.drawRoundRect(start - r, y - r, end + r, y + r, r, r, p);
        p.setShader(null);
        if (!spectrum) {
            p.setColor(color);
            canvas.drawRoundRect((rtl ? x : start) - r, y - r, (rtl ? end : x) + r, y + r, r, r, p);
        }
        if (isPressed() || isFocused()) {
            p.setColor(NexogramDesignUi.alpha(NexogramDesign.readable(color, surface, 3), 38));
            canvas.drawCircle(x, y, dp(15), p);
        }
        p.setColor(NexogramDesignUi.alpha(NexogramDesign.foreground(surface), 80));
        canvas.drawCircle(x, y, dp(12), p);
        p.setColor(0xffffffff);
        canvas.drawCircle(x, y, dp(11), p);
        p.setColor(color);
        canvas.drawCircle(x, y, dp(8), p);
    }
}
