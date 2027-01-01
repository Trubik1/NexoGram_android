package org.telegram.ui.Components;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.view.View;
import android.view.animation.OvershootInterpolator;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

import com.radolyn.ayugram.nexogram.NexogramRoundFaceFx;

import static org.telegram.messenger.AndroidUtilities.dp;

/**
 * Compact floating strip of real-time face effect toggles shown along the
 * bottom inner arc of the round video preview.
 */
public final class NexogramRoundFaceFxBar extends FrameLayout {

    public interface OnModeSelectedListener {
        void onModeSelected(int mode);
    }

    private static final int ACTIVE_ACCENT = 0xFFFFD60A;
    private static final int ACTIVE_PILL_BG = 0x44FFD60A;
    private static final int INACTIVE_PILL_BG = 0x66101218;
    private static final int INACTIVE_ICON = 0xF0FFFFFF;

    private final LinearLayout strip;
    private final TextView labelToast;
    private final IconButton[] buttons;
    private final Runnable hideLabelRunnable;
    private OnModeSelectedListener listener;
    private int selectedMode = NexogramRoundFaceFx.MODE_OFF;

    public NexogramRoundFaceFxBar(Context context) {
        super(context);
        setClipChildren(false);
        setClipToPadding(false);

        labelToast = new TextView(context);
        labelToast.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 13f);
        labelToast.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
        labelToast.setTextColor(0xFFFFFFFF);
        labelToast.setSingleLine(true);
        labelToast.setEllipsize(TextUtils.TruncateAt.END);
        labelToast.setPadding(dp(10), dp(4), dp(10), dp(4));
        GradientDrawable toastBg = new GradientDrawable();
        toastBg.setCornerRadius(dp(12));
        toastBg.setColor(0xC8101218);
        toastBg.setStroke(dp(0.75f), 0x33FFFFFF);
        labelToast.setBackground(toastBg);
        labelToast.setAlpha(0f);
        labelToast.setVisibility(GONE);
        addView(labelToast, LayoutHelper.createFrame(
                LayoutHelper.WRAP_CONTENT,
                LayoutHelper.WRAP_CONTENT,
                Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL,
                0, 0, 0, 62
        ));

        strip = new LinearLayout(context);
        strip.setOrientation(LinearLayout.HORIZONTAL);
        strip.setGravity(Gravity.BOTTOM);
        strip.setClipChildren(false);
        strip.setClipToPadding(false);
        strip.setPadding(dp(4), dp(4), dp(4), dp(0));

        final int[] order = NexogramRoundFaceFx.STRIP_ORDER;
        // Subtle upward arc so outer icons hug the bottom edge of the circle without clipping.
        final int[] arcLiftDp = new int[] { 18, 6, 0, 6, 18 };
        buttons = new IconButton[order.length];
        for (int i = 0; i < order.length; i++) {
            final int mode = order[i];
            final IconButton btn = new IconButton(context, mode);
            btn.setContentDescription(NexogramRoundFaceFx.modeName(mode));
            btn.setSelectedState(mode == selectedMode, false);
            btn.setOnClickListener(v -> {
                setSelectedMode(mode, true, true);
                try {
                    v.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
                } catch (Exception ignore) {
                }
                if (listener != null) {
                    listener.onModeSelected(mode);
                }
            });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(dp(40), dp(40));
            if (i > 0) {
                lp.leftMargin = dp(4);
            }
            lp.bottomMargin = dp(arcLiftDp[i]);
            strip.addView(btn, lp);
            buttons[i] = btn;
        }
        addView(strip, LayoutHelper.createFrame(
                LayoutHelper.WRAP_CONTENT,
                LayoutHelper.WRAP_CONTENT,
                Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL
        ));

        hideLabelRunnable = () -> labelToast.animate()
                .alpha(0f)
                .translationY(dp(4))
                .setDuration(180)
                .withEndAction(() -> labelToast.setVisibility(GONE))
                .start();
    }

    public void setListener(OnModeSelectedListener listener) {
        this.listener = listener;
    }

    public void setSelectedMode(int mode, boolean animated, boolean showLabel) {
        final int normalized = NexogramRoundFaceFx.normalizeMode(mode);
        selectedMode = normalized;
        for (IconButton btn : buttons) {
            btn.setSelectedState(btn.mode == normalized, animated);
        }
        removeCallbacks(hideLabelRunnable);
        labelToast.animate().cancel();
        if (!showLabel) {
            labelToast.setVisibility(GONE);
            labelToast.setAlpha(0f);
        } else {
            labelToast.setText(NexogramRoundFaceFx.modeName(normalized));
            labelToast.setVisibility(VISIBLE);
            labelToast.setTranslationY(dp(4));
            labelToast.animate().alpha(1f).translationY(0f).setDuration(150).start();
            postDelayed(hideLabelRunnable, 1150L);
        }
    }

    public int getSelectedMode() {
        return selectedMode;
    }

    @Override
    public boolean dispatchTouchEvent(MotionEvent ev) {
        // Keep taps inside the strip from triggering the preview zoom dial underneath.
        if (getVisibility() == VISIBLE && getAlpha() > 0.1f) {
            if (ev.getActionMasked() == MotionEvent.ACTION_DOWN) {
                final float x = ev.getX();
                final float y = ev.getY();
                if (x >= strip.getLeft() && x <= strip.getRight()
                        && y >= strip.getTop() && y <= strip.getBottom()) {
                    for (IconButton btn : buttons) {
                        float bx = x - strip.getLeft();
                        float by = y - strip.getTop();
                        if (bx >= btn.getLeft() && bx <= btn.getRight()
                                && by >= btn.getTop() && by <= btn.getBottom()) {
                            if (getParent() != null) {
                                getParent().requestDisallowInterceptTouchEvent(true);
                            }
                            break;
                        }
                    }
                }
            }
        }
        return getVisibility() == VISIBLE && getAlpha() > 0.1f && super.dispatchTouchEvent(ev);
    }

    @Override
    protected void onDetachedFromWindow() {
        removeCallbacks(hideLabelRunnable);
        labelToast.animate().cancel();
        super.onDetachedFromWindow();
    }

    private static final class IconButton extends View {
        final int mode;
        private boolean selected;
        private final Paint strokePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint fillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint bgPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF rect = new RectF();
        private final Path path = new Path();

        IconButton(Context context, int mode) {
            super(context);
            this.mode = mode;
            strokePaint.setStyle(Paint.Style.STROKE);
            strokePaint.setStrokeCap(Paint.Cap.ROUND);
            strokePaint.setStrokeJoin(Paint.Join.ROUND);
            fillPaint.setStyle(Paint.Style.FILL);
            bgPaint.setStyle(Paint.Style.FILL);
            bgPaint.setColor(ACTIVE_PILL_BG);
        }

        void setSelectedState(boolean selected, boolean animated) {
            animate().cancel();
            this.selected = selected;
            setSelected(selected);
            invalidate();
            if (animated) {
                animate()
                        .scaleX(selected ? 1.10f : 1f)
                        .scaleY(selected ? 1.10f : 1f)
                        .setDuration(180)
                        .setInterpolator(new OvershootInterpolator(1.6f))
                        .start();
            } else {
                setScaleX(selected ? 1.06f : 1f);
                setScaleY(selected ? 1.06f : 1f);
            }
        }

        @Override
        protected void onDraw(Canvas canvas) {
            final float w = getWidth();
            final float h = getHeight();
            final float cx = w * 0.5f;
            final float cy = h * 0.5f;
            final int color = selected ? ACTIVE_ACCENT : INACTIVE_ICON;

            float bgR = Math.min(w, h) * 0.405f;
            bgPaint.setColor(selected ? ACTIVE_PILL_BG : INACTIVE_PILL_BG);
            canvas.drawCircle(cx, cy, bgR, bgPaint);
            if (selected) {
                strokePaint.setColor(0x99FFD60A);
                strokePaint.setStrokeWidth(dp(1.1f));
                canvas.drawCircle(cx, cy, bgR - dp(0.6f), strokePaint);
            }

            strokePaint.setColor(color);
            strokePaint.setStrokeWidth(dp(1.6f));
            fillPaint.setColor(color);

            switch (mode) {
                case NexogramRoundFaceFx.MODE_OFF: {
                    float r = dp(7.2f);
                    canvas.drawCircle(cx, cy, r, strokePaint);
                    float d = r * 0.72f;
                    canvas.drawLine(cx - d, cy + d, cx + d, cy - d, strokePaint);
                    break;
                }
                case NexogramRoundFaceFx.MODE_SMOOTH: {
                    // 4-point sparkle + tiny companion dot (beauty/retouch)
                    drawStar4(canvas, cx - dp(1.5f), cy + dp(0.6f), dp(6.8f), dp(2.0f));
                    drawStar4(canvas, cx + dp(5.5f), cy - dp(4.8f), dp(3.0f), dp(0.9f));
                    break;
                }
                case NexogramRoundFaceFx.MODE_PIXELATE: {
                    // 3x3 rounded pixel mosaic grid
                    float cell = dp(3.3f);
                    float gap = dp(1.5f);
                    float total = cell * 3f + gap * 2f;
                    float x0 = cx - total * 0.5f;
                    float y0 = cy - total * 0.5f;
                    float cr = dp(0.9f);
                    for (int row = 0; row < 3; row++) {
                        for (int col = 0; col < 3; col++) {
                            float l = x0 + col * (cell + gap);
                            float t = y0 + row * (cell + gap);
                            rect.set(l, t, l + cell, t + cell);
                            if ((row + col) % 2 == 0) {
                                canvas.drawRoundRect(rect, cr, cr, fillPaint);
                            } else {
                                strokePaint.setStrokeWidth(dp(1.25f));
                                canvas.drawRoundRect(rect, cr, cr, strokePaint);
                            }
                        }
                    }
                    break;
                }
                case NexogramRoundFaceFx.MODE_BIG_FACE: {
                    // Playful enlarged Snapchat-style cartoon eyes
                    float ew = dp(5.4f);
                    float eh = dp(7.0f);
                    float gap = dp(0.8f);
                    rect.set(cx - gap - ew, cy - eh * 0.5f, cx - gap, cy + eh * 0.5f);
                    canvas.drawOval(rect, strokePaint);
                    rect.set(cx + gap, cy - eh * 0.5f, cx + gap + ew, cy + eh * 0.5f);
                    canvas.drawOval(rect, strokePaint);
                    canvas.drawCircle(cx - gap - ew * 0.38f, cy + dp(0.6f), dp(1.65f), fillPaint);
                    canvas.drawCircle(cx + gap + ew * 0.38f, cy + dp(0.6f), dp(1.65f), fillPaint);
                    break;
                }
                case NexogramRoundFaceFx.MODE_BLUR: {
                    // Soft horizontal blur bars inside a circle
                    float r = dp(7.2f);
                    strokePaint.setStrokeWidth(dp(1.5f));
                    canvas.drawLine(cx - r * 0.55f, cy - dp(4.2f), cx + r * 0.55f, cy - dp(4.2f), strokePaint);
                    canvas.drawLine(cx - r * 0.90f, cy - dp(1.4f), cx + r * 0.90f, cy - dp(1.4f), strokePaint);
                    canvas.drawLine(cx - r * 0.90f, cy + dp(1.4f), cx + r * 0.90f, cy + dp(1.4f), strokePaint);
                    canvas.drawLine(cx - r * 0.55f, cy + dp(4.2f), cx + r * 0.55f, cy + dp(4.2f), strokePaint);
                    break;
                }
            }
        }

        private void drawStar4(Canvas canvas, float cx, float cy, float outer, float inner) {
            path.reset();
            path.moveTo(cx, cy - outer);
            path.quadTo(cx + inner * 0.35f, cy - inner * 0.35f, cx + outer, cy);
            path.quadTo(cx + inner * 0.35f, cy + inner * 0.35f, cx, cy + outer);
            path.quadTo(cx - inner * 0.35f, cy + inner * 0.35f, cx - outer, cy);
            path.quadTo(cx - inner * 0.35f, cy - inner * 0.35f, cx, cy - outer);
            path.close();
            canvas.drawPath(path, fillPaint);
        }
    }
}
