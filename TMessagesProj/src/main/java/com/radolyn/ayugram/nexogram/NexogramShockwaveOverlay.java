package com.radolyn.ayugram.nexogram;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.ValueAnimator;
import android.app.Activity;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapShader;
import android.graphics.Canvas;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.RadialGradient;
import android.graphics.RuntimeShader;
import android.graphics.Shader;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.view.PixelCopy;
import android.view.View;
import android.view.ViewGroup;
import android.view.animation.LinearInterpolator;
import android.view.animation.OvershootInterpolator;

import androidx.annotation.NonNull;

/** A traveling lens centered on the ghost toggle. */
public class NexogramShockwaveOverlay extends View {
    private static final String AGSL_SRC =
            "uniform shader u_tex;" +
            "uniform float2 u_center;" +
            "uniform float u_radius, u_width, u_fade;" +
            "uniform float3 u_tint;" +
            "half4 main(float2 p) {" +
            "    float2 delta = p - u_center;" +
            "    float d = length(delta);" +
            "    float x = (d - u_radius) / u_width;" +
            "    if (abs(x) >= 1.0) return half4(0.0);" +
            "    float envelope = 1.0 - smoothstep(0.0, 1.0, abs(x));" +
            "    float a = envelope * u_fade * smoothstep(0.0, 0.55 * u_width, d);" +
            "    float shift = sin(x * 3.141593) * u_width * 0.17 * a;" +
            "    half3 color = u_tex.eval(p - delta * (shift / max(d, 1.0))).rgb;" +
            "    float rim = 1.0 - smoothstep(0.0, 0.20, abs(x - 0.24));" +
            "    color = mix(color, half3(u_tint), half(0.045 + 0.16 * rim));" +
            "    return half4(color * half(a), half(a));" +
            "}";

    private final float centerX;
    private final float centerY;
    private final boolean activating;
    private final Paint agslPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint ringPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final ValueAnimator animator = ValueAnimator.ofFloat(0f, 1f);
    private RuntimeShader runtimeShader;
    private float progress;

    private NexogramShockwaveOverlay(Context context, float cx, float cy, boolean activating) {
        super(context);
        centerX = cx;
        centerY = cy;
        this.activating = activating;
        ringPaint.setStyle(Paint.Style.STROKE);
    }

    public static void trigger(Activity activity, View anchor, boolean activating) {
        if (activity == null || activity.isFinishing() || activity.isDestroyed()) return;
        ViewGroup root = (ViewGroup) activity.getWindow().getDecorView();
        if (root == null || root.getWidth() <= 0 || root.getHeight() <= 0) return;

        int w = root.getWidth();
        int h = root.getHeight();
        for (int i = root.getChildCount() - 1; i >= 0; i--) {
            View child = root.getChildAt(i);
            if (child instanceof NexogramShockwaveOverlay) {
                root.removeView(child);
            }
        }

        float cx = w * 0.85f;
        float cy = h * 0.08f;
        if (anchor != null) {
            int[] loc = new int[2];
            int[] rootLoc = new int[2];
            anchor.getLocationInWindow(loc);
            root.getLocationInWindow(rootLoc);
            cx = (loc[0] - rootLoc[0]) + anchor.getWidth() * 0.5f;
            cy = (loc[1] - rootLoc[1]) + anchor.getHeight() * 0.5f;
        }
        NexogramShockwaveOverlay overlay = new NexogramShockwaveOverlay(activity, cx, cy, activating);
        root.addView(overlay, new ViewGroup.LayoutParams(w, h));
        if (anchor != null) {
            anchor.animate().cancel();
            anchor.setScaleX(0.86f);
            anchor.setScaleY(0.86f);
            anchor.animate().scaleX(1f).scaleY(1f).setDuration(320)
                    .setInterpolator(new OvershootInterpolator(1.6f)).start();
        }
        if (Build.VERSION.SDK_INT >= 33 && root.isHardwareAccelerated()) {
            overlay.capture(activity, w, h);
        }
        overlay.start();
    }

    @android.annotation.TargetApi(33)
    private void capture(Activity activity, int w, int h) {
        // Keep the first frame transparent. The fallback ring can run while PixelCopy finishes.
        try {
            Bitmap bitmap = Bitmap.createBitmap(Math.max(1, w / 2), Math.max(1, h / 2), Bitmap.Config.ARGB_8888);
            PixelCopy.request(activity.getWindow(), bitmap, result -> {
                if (result != PixelCopy.SUCCESS || getParent() == null) {
                    bitmap.recycle();
                    return;
                }
                try {
                    BitmapShader source = new BitmapShader(bitmap, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP);
                    Matrix matrix = new Matrix();
                    matrix.setScale((float) w / bitmap.getWidth(), (float) h / bitmap.getHeight());
                    source.setLocalMatrix(matrix);
                    source.setFilterMode(BitmapShader.FILTER_MODE_LINEAR);
                    RuntimeShader lens = new RuntimeShader(AGSL_SRC);
                    lens.setInputShader("u_tex", source);
                    lens.setFloatUniform("u_center", centerX, centerY);
                    if (activating) {
                        lens.setFloatUniform("u_tint", 0.26f, 0.93f, 0.69f);
                    } else {
                        lens.setFloatUniform("u_tint", 0.72f, 0.80f, 1f);
                    }
                    agslPaint.setShader(lens);
                    runtimeShader = lens;
                } catch (IllegalArgumentException ignored) {
                    bitmap.recycle();
                }
            }, new Handler(Looper.getMainLooper()));
        } catch (IllegalArgumentException | OutOfMemoryError ignored) {
            // The gradient ring needs no snapshot.
        }
    }

    private void start() {
        animator.setDuration(780);
        animator.setInterpolator(new LinearInterpolator());
        animator.addUpdateListener(anim -> {
            progress = (float) anim.getAnimatedValue();
            invalidate();
        });
        animator.addListener(new AnimatorListenerAdapter() {
            @Override
            public void onAnimationEnd(Animator animation) {
                post(() -> {
                    if (getParent() instanceof ViewGroup parent) parent.removeView(NexogramShockwaveOverlay.this);
                });
            }
        });
        animator.start();
    }

    @Override
    protected void onDetachedFromWindow() {
        animator.removeAllListeners();
        animator.cancel();
        super.onDetachedFromWindow();
    }

    @Override
    protected void onDraw(@NonNull Canvas canvas) {
        float distance = (float) Math.hypot(Math.max(centerX, getWidth() - centerX),
                Math.max(centerY, getHeight() - centerY));
        float width = Math.min(Math.min(getWidth(), getHeight()) * 0.22f,
                92f * getResources().getDisplayMetrics().density);
        float radius = NexogramGhostMotion.radius(progress, distance, width);
        float fade = NexogramGhostMotion.opacity(progress);
        if (fade <= 0f || width <= 0f) return;

        if (runtimeShader != null && canvas.isHardwareAccelerated()) {
            runtimeShader.setFloatUniform("u_radius", radius);
            runtimeShader.setFloatUniform("u_width", width);
            runtimeShader.setFloatUniform("u_fade", fade);
            canvas.drawRect(0, 0, getWidth(), getHeight(), agslPaint);
            return;
        }

        float outer = radius + width;
        float inner = Math.max(0, radius - width);
        float peak = radius / outer;
        int rgb = activating ? 0x0043EDB0 : 0x00B8CCFF;
        ringPaint.setAlpha(Math.round(100 * fade));
        ringPaint.setStrokeWidth(outer - inner);
        ringPaint.setShader(new RadialGradient(centerX, centerY, outer,
                new int[]{rgb, rgb | 0xFF000000, rgb},
                new float[]{inner / outer, peak, 1f}, Shader.TileMode.CLAMP));
        canvas.drawCircle(centerX, centerY, (inner + outer) / 2f, ringPaint);
    }
}
