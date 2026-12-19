package com.radolyn.ayugram.nexogram;

import android.animation.ValueAnimator;
import android.annotation.SuppressLint;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.drawable.GradientDrawable;
import android.os.SystemClock;
import android.view.MotionEvent;
import android.view.View;
import android.view.animation.PathInterpolator;

import androidx.annotation.NonNull;

import org.telegram.messenger.AndroidUtilities;

/**
 * Material Design 3 Expressive UI helpers for Nexogram dialogs, cards,
 * morphing buttons, switches, and wavy progress bars.
 */
public final class NexogramM3Ui {

    private static final PathInterpolator M3_SPRING = new PathInterpolator(0.22f, 1.0f, 0.36f, 1.0f);

    private NexogramM3Ui() {
    }

    /**
     * Attaches an M3 Expressive shape-morphing and spring-press animation to any View.
     * On press, corners morph from baseRadiusDp (e.g. 24dp pill) to pressedRadiusDp (e.g. 10dp squircle)
     * and the view scales slightly inward, rebounding smoothly on release.
     */
    @SuppressLint("ClickableViewAccessibility")
    public static void attachButtonMorph(View view, int bgColor, int strokeColor, int strokeWidthDp, int baseRadiusDp, int pressedRadiusDp) {
        if (view == null) return;
        final float baseRad = AndroidUtilities.dp(baseRadiusDp);
        final float pressRad = AndroidUtilities.dp(pressedRadiusDp);
        final GradientDrawable bg = new GradientDrawable();
        bg.setColor(bgColor);
        bg.setCornerRadius(baseRad);
        if (strokeWidthDp > 0 && strokeColor != 0) {
            bg.setStroke(AndroidUtilities.dp(strokeWidthDp), strokeColor);
        }
        view.setBackground(bg);

        final float[] currentT = new float[]{0f};
        final ValueAnimator[] animHolder = new ValueAnimator[1];

        view.setOnTouchListener((v, event) -> {
            int action = event.getActionMasked();
            if (action == MotionEvent.ACTION_DOWN) {
                animateMorph(v, bg, baseRad, pressRad, currentT, animHolder, 1f);
            } else if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) {
                animateMorph(v, bg, baseRad, pressRad, currentT, animHolder, 0f);
            }
            return false;
        });
    }

    private static void animateMorph(View view, GradientDrawable bg, float baseRad, float pressRad, float[] currentT, ValueAnimator[] animHolder, float target) {
        if (animHolder[0] != null) {
            animHolder[0].cancel();
        }
        ValueAnimator anim = ValueAnimator.ofFloat(currentT[0], target);
        anim.setDuration(target > 0.5f ? 140 : 240);
        anim.setInterpolator(M3_SPRING);
        anim.addUpdateListener(a -> {
            float t = (float) a.getAnimatedValue();
            currentT[0] = t;
            bg.setCornerRadius(baseRad + (pressRad - baseRad) * t);
            float scale = 1f - 0.045f * t;
            view.setScaleX(scale);
            view.setScaleY(scale);
        });
        animHolder[0] = anim;
        anim.start();
    }

    /**
     * Styles a container as an M3 Expressive surface card with a crisp Liquid Glass hairline border.
     */
    public static void applyLiquidGlassCard(View view, int bgColor, int strokeColor, int radiusDp) {
        if (view == null) return;
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(bgColor);
        bg.setCornerRadius(AndroidUtilities.dp(radiusDp));
        bg.setStroke(Math.max(1, AndroidUtilities.dp(1)), strokeColor);
        view.setBackground(bg);
    }

    public static void applyTransparentWindow(android.app.Dialog dialog) {
        if (dialog != null && dialog.getWindow() != null) {
            dialog.getWindow().setBackgroundDrawableResource(android.R.color.transparent);
        }
    }

    /**
     * Material 3 Expressive wavy linear progress bar (used for APK download, voice model download, AI loading).
     */
    public static final class WavyProgressView extends View {
        private final Paint activePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint trackPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint dotPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path wavePath = new Path();

        private float progress = 0f;
        private boolean indeterminate = false;
        private boolean active = true;
        private float amplitudeFactor = 1f;
        private float phase = 0f;
        private long lastFrameMs = 0L;

        public WavyProgressView(Context context, int activeColor, int trackColor) {
            super(context);
            activePaint.setStyle(Paint.Style.STROKE);
            activePaint.setStrokeCap(Paint.Cap.ROUND);
            activePaint.setStrokeJoin(Paint.Join.ROUND);
            activePaint.setStrokeWidth(AndroidUtilities.dp(4.2f));
            activePaint.setColor(activeColor);

            trackPaint.setStyle(Paint.Style.STROKE);
            trackPaint.setStrokeCap(Paint.Cap.ROUND);
            trackPaint.setStrokeWidth(AndroidUtilities.dp(4.2f));
            trackPaint.setColor(trackColor);

            dotPaint.setStyle(Paint.Style.FILL);
            dotPaint.setColor(activeColor);
        }

        public void setColors(int activeColor, int trackColor) {
            activePaint.setColor(activeColor);
            trackPaint.setColor(trackColor);
            dotPaint.setColor(activeColor);
            invalidate();
        }

        public void setProgress(float value) {
            this.indeterminate = false;
            this.progress = Math.max(0f, Math.min(1f, value));
            invalidate();
        }

        public void setIndeterminate(boolean indeterminate) {
            this.indeterminate = indeterminate;
            invalidate();
        }

        public void setActive(boolean active) {
            this.active = active;
            invalidate();
        }

        @Override
        protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
            int w = MeasureSpec.getSize(widthMeasureSpec);
            int h = AndroidUtilities.dp(20);
            setMeasuredDimension(w, resolveSize(h, heightMeasureSpec));
        }

        @Override
        protected void onDraw(@NonNull Canvas canvas) {
            super.onDraw(canvas);
            int w = getWidth();
            int h = getHeight();
            if (w <= 0 || h <= 0) return;

            long now = SystemClock.uptimeMillis();
            if (lastFrameMs == 0L) lastFrameMs = now;
            float dt = Math.min(0.05f, Math.max(0.001f, (now - lastFrameMs) / 1000f));
            lastFrameMs = now;

            if (active) {
                amplitudeFactor = Math.min(1f, amplitudeFactor + dt * 5.5f);
                phase += dt * 4.2f;
            } else {
                amplitudeFactor = Math.max(0f, amplitudeFactor - dt * 5.5f);
            }

            float pad = AndroidUtilities.dp(5f);
            float cy = h * 0.5f;
            float endAll = w - pad;
            float totalW = endAll - pad;
            if (totalW <= 8f) return;

            float gap = AndroidUtilities.dp(8f);
            float dotR = AndroidUtilities.dp(2.1f);
            float amp = AndroidUtilities.dp(3.0f) * amplitudeFactor;
            float waveLen = AndroidUtilities.dp(26f);

            if (indeterminate) {
                // Clean non-overlapping M3 Expressive segments: track | gap | wave | gap | track
                float cycle = (now % 1500L) / 1500f;
                float segLen = totalW * (0.28f + 0.14f * (float) Math.sin(cycle * Math.PI));
                float segStart = pad + (totalW + segLen) * cycle - segLen;
                float segEnd = segStart + segLen;
                float aStart = Math.max(pad, segStart);
                float aEnd = Math.min(endAll, segEnd);

                if (aStart - gap > pad) {
                    canvas.drawLine(pad, cy, aStart - gap, cy, trackPaint);
                }
                if (aEnd > aStart + 2f) {
                    drawWaveSegment(canvas, aStart, aEnd, pad, cy, waveLen, amp);
                }
                if (aEnd + gap < endAll) {
                    canvas.drawLine(aEnd + gap, cy, endAll, cy, trackPaint);
                }
                if (aEnd + gap < endAll - dotR) {
                    canvas.drawCircle(endAll, cy, dotR, dotPaint);
                }
            } else {
                // Exact M3 Expressive determinate bar: wavy [0..endX] | clean gap | flat gray track [endX+gap..end] | stop dot
                float endX = pad + totalW * progress;
                if (progress > 0.005f && endX > pad + 1f) {
                    drawWaveSegment(canvas, pad, Math.min(endAll, endX), pad, cy, waveLen, amp);
                }
                float trackStart = progress <= 0.005f ? pad : (endX + gap);
                if (trackStart < endAll - 1f) {
                    canvas.drawLine(trackStart, cy, endAll, cy, trackPaint);
                    // Crisp stop indicator dot at right end (matches M3 Expressive spec)
                    canvas.drawCircle(endAll, cy, dotR, dotPaint);
                } else if (progress < 0.995f) {
                    canvas.drawCircle(endAll, cy, dotR, dotPaint);
                }
            }

            if (active || amplitudeFactor > 0.01f) {
                postInvalidateOnAnimation();
            }
        }

        private void drawWaveSegment(Canvas canvas, float startX, float endX, float originX, float cy, float waveLen, float amp) {
            wavePath.reset();
            float step = AndroidUtilities.dp(1.5f);
            boolean first = true;
            for (float x = startX; x <= endX; x += step) {
                float y = cy + (float) Math.sin(((x - originX) / waveLen) * Math.PI * 2.0 - phase) * amp;
                if (first) {
                    wavePath.moveTo(x, y);
                    first = false;
                } else {
                    wavePath.lineTo(x, y);
                }
            }
            float lastY = cy + (float) Math.sin(((endX - originX) / waveLen) * Math.PI * 2.0 - phase) * amp;
            wavePath.lineTo(endX, lastY);
            canvas.drawPath(wavePath, activePaint);
        }
    }

    /**
     * Compact Material 3 Expressive Switch with spring thumb, press expansion, and Canvas check/cross icon.
     */
    public static final class ExpressiveSwitch extends View {
        public interface OnCheckedChangeListener {
            void onChanged(boolean checked);
        }

        private final Paint trackPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint strokePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint thumbPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint iconPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF trackRect = new RectF();

        private boolean checked;
        private float progress;
        private boolean pressed;
        private float pressT = 0f;
        private int accentColor = 0xFF6750A4;
        private int onAccentColor = Color.WHITE;
        private int trackOffColor = 0xFF36343B;
        private int outlineColor = 0xFF938F99;
        private ValueAnimator animator;
        private OnCheckedChangeListener listener;

        public ExpressiveSwitch(Context context, boolean initial) {
            super(context);
            this.checked = initial;
            this.progress = initial ? 1f : 0f;
            strokePaint.setStyle(Paint.Style.STROKE);
            strokePaint.setStrokeWidth(AndroidUtilities.dp(2));
            iconPaint.setStyle(Paint.Style.STROKE);
            iconPaint.setStrokeCap(Paint.Cap.ROUND);
            iconPaint.setStrokeJoin(Paint.Join.ROUND);
            iconPaint.setStrokeWidth(AndroidUtilities.dp(1.8f));
            setClickable(true);
            setOnClickListener(v -> toggle());
        }

        public void setColors(int accent, int onAccent, int trackOff, int outline) {
            this.accentColor = accent;
            this.onAccentColor = onAccent;
            this.trackOffColor = trackOff;
            this.outlineColor = outline;
            invalidate();
        }

        public void setOnCheckedChangeListener(OnCheckedChangeListener l) {
            this.listener = l;
        }

        public boolean isChecked() {
            return checked;
        }

        public void setChecked(boolean value, boolean animated) {
            if (this.checked == value) return;
            this.checked = value;
            if (!animated) {
                this.progress = value ? 1f : 0f;
                invalidate();
                return;
            }
            if (animator != null) animator.cancel();
            animator = ValueAnimator.ofFloat(progress, value ? 1f : 0f);
            animator.setDuration(260);
            animator.setInterpolator(M3_SPRING);
            animator.addUpdateListener(a -> {
                progress = (float) a.getAnimatedValue();
                invalidate();
            });
            animator.start();
        }

        private void toggle() {
            setChecked(!checked, true);
            if (listener != null) {
                listener.onChanged(checked);
            }
        }

        @SuppressLint("ClickableViewAccessibility")
        @Override
        public boolean onTouchEvent(MotionEvent event) {
            int action = event.getActionMasked();
            if (action == MotionEvent.ACTION_DOWN) {
                pressed = true;
                invalidate();
            } else if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) {
                pressed = false;
                invalidate();
            }
            return super.onTouchEvent(event);
        }

        @Override
        protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
            setMeasuredDimension(AndroidUtilities.dp(52), AndroidUtilities.dp(32));
        }

        @Override
        protected void onDraw(@NonNull Canvas canvas) {
            super.onDraw(canvas);
            float w = getWidth();
            float h = getHeight();
            float pad = AndroidUtilities.dp(1);
            trackRect.set(pad, pad, w - pad, h - pad);
            float r = trackRect.height() * 0.5f;

            pressT += ((pressed ? 1f : 0f) - pressT) * 0.35f;
            if (Math.abs((pressed ? 1f : 0f) - pressT) > 0.01f) {
                postInvalidateOnAnimation();
            }

            trackPaint.setColor(blendColor(trackOffColor, accentColor, progress));
            canvas.drawRoundRect(trackRect, r, r, trackPaint);

            if (progress < 0.99f) {
                strokePaint.setColor(outlineColor);
                strokePaint.setAlpha((int) ((1f - progress) * 255));
                canvas.drawRoundRect(trackRect, r, r, strokePaint);
            }

            float thumbMinR = AndroidUtilities.dp(8);
            float thumbMaxR = AndroidUtilities.dp(12);
            float thumbR = thumbMinR + (thumbMaxR - thumbMinR) * progress + AndroidUtilities.dp(1.8f) * pressT;
            float startCx = pad + AndroidUtilities.dp(15);
            float endCx = w - pad - AndroidUtilities.dp(15);
            float cx = startCx + (endCx - startCx) * progress;
            float cy = h * 0.5f;

            thumbPaint.setColor(blendColor(outlineColor, onAccentColor, progress));
            canvas.drawCircle(cx, cy, thumbR, thumbPaint);

            // Draw crisp checkmark when checked
            if (progress > 0.35f) {
                float a = (progress - 0.35f) / 0.65f;
                iconPaint.setColor(accentColor);
                iconPaint.setAlpha((int) (a * 255));
                float s = AndroidUtilities.dp(4.2f) * a;
                canvas.drawLine(cx - s * 0.85f, cy + s * 0.05f, cx - s * 0.2f, cy + s * 0.7f, iconPaint);
                canvas.drawLine(cx - s * 0.2f, cy + s * 0.7f, cx + s * 0.95f, cy - s * 0.6f, iconPaint);
            }
        }

        private static int blendColor(int c1, int c2, float t) {
            int a = (int) (Color.alpha(c1) + (Color.alpha(c2) - Color.alpha(c1)) * t);
            int r = (int) (Color.red(c1) + (Color.red(c2) - Color.red(c1)) * t);
            int g = (int) (Color.green(c1) + (Color.green(c2) - Color.green(c1)) * t);
            int b = (int) (Color.blue(c1) + (Color.blue(c2) - Color.blue(c1)) * t);
            return Color.argb(a, r, g, b);
        }
    }
}
