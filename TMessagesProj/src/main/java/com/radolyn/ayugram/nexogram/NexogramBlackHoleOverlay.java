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
import android.view.View;
import android.view.ViewGroup;
import android.view.animation.PathInterpolator;

import androidx.annotation.NonNull;

/**
 * Black Hole message deletion effect inspired by mokaGram:
 * captures the deleted message view into a Bitmap and pulls its pixels
 * into a swirling gravitational singularity with an accretion ring.
 */
public class NexogramBlackHoleOverlay extends View {

    private static final String AGSL_BLACK_HOLE =
            "uniform shader u_tex;\n" +
            "uniform float2 u_res;\n" +
            "uniform float2 u_center;\n" +
            "uniform float u_progress;\n" +
            "half4 main(float2 fragCoord) {\n" +
            "    float2 delta = fragCoord - u_center;\n" +
            "    float maxR = max(u_res.x, u_res.y) * 0.65;\n" +
            "    float r = length(delta) / maxR;\n" +
            "    float p = u_progress;\n" +
            "    float horizon = 0.03 + p * 0.42;\n" +
            "    if (r < horizon * 0.55) {\n" +
            "        float coreA = (1.0 - smoothstep(0.65, 1.0, p)) * 0.92;\n" +
            "        return half4(0.0, 0.0, 0.0, half(coreA));\n" +
            "    }\n" +
            "    float pull = 1.0 + p * 2.4 * exp(-r * 1.4);\n" +
            "    float swirl = p * 8.5 * exp(-r * 1.8);\n" +
            "    float s = sin(swirl);\n" +
            "    float c = cos(swirl);\n" +
            "    float2 rot = float2(delta.x * c - delta.y * s, delta.x * s + delta.y * c);\n" +
            "    float2 src = u_center + rot * pull;\n" +
            "    float inBounds = step(0.0, src.x) * step(src.x, u_res.x) * step(0.0, src.y) * step(src.y, u_res.y);\n" +
            "    half4 texCol = u_tex.eval(clamp(src, float2(0.0), u_res - 1.0));\n" +
            "    float fade = (1.0 - smoothstep(0.62, 1.0, p)) * inBounds;\n" +
            "    float ringDist = abs(r - horizon * 0.72);\n" +
            "    float ring = exp(-ringDist * ringDist * 180.0) * (1.0 - smoothstep(0.70, 1.0, p));\n" +
            "    half3 glow = half3(0.42, 0.28, 0.95) * half(ring * 1.2);\n" +
            "    half3 outRgb = texCol.rgb * half(fade) + glow;\n" +
            "    float outA = clamp(texCol.a * fade + ring * 0.85, 0.0, 1.0);\n" +
            "    return half4(outRgb, half(outA));\n" +
            "}\n";

    private final Bitmap snapshot;
    private final float originX;
    private final float originY;
    private final int viewW;
    private final int viewH;
    private final Paint shaderPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint fallbackPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint holePaint = new Paint(Paint.ANTI_ALIAS_FLAG);

    private RuntimeShader runtimeShader;
    private float progress = 0f;

    private NexogramBlackHoleOverlay(Context context, Bitmap snapshot, float ox, float oy, int vw, int vh) {
        super(context);
        this.snapshot = snapshot;
        this.originX = ox;
        this.originY = oy;
        this.viewW = vw;
        this.viewH = vh;
        setLayerType(LAYER_TYPE_HARDWARE, null);

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && snapshot != null) {
            try {
                runtimeShader = new RuntimeShader(AGSL_BLACK_HOLE);
                BitmapShader bs = new BitmapShader(snapshot, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP);
                if (snapshot.getWidth() != vw || snapshot.getHeight() != vh) {
                    Matrix m = new Matrix();
                    m.setScale((float) vw / snapshot.getWidth(), (float) vh / snapshot.getHeight());
                    bs.setLocalMatrix(m);
                }
                runtimeShader.setInputShader("u_tex", bs);
                shaderPaint.setShader(runtimeShader);
            } catch (Throwable ignored) {
                runtimeShader = null;
            }
        }
    }

    public static void triggerForView(Activity activity, View targetView) {
        if (activity == null || targetView == null || activity.isFinishing() || activity.isDestroyed()) return;
        int w = targetView.getWidth();
        int h = targetView.getHeight();
        if (w <= 8 || h <= 8) return;

        ViewGroup root = (ViewGroup) activity.getWindow().getDecorView();
        if (root == null) return;

        int[] loc = new int[2];
        int[] rootLoc = new int[2];
        targetView.getLocationInWindow(loc);
        root.getLocationInWindow(rootLoc);
        float ox = loc[0] - rootLoc[0];
        float oy = loc[1] - rootLoc[1];

        Bitmap bmp;
        try {
            int sw = Math.max(1, w / 2);
            int sh = Math.max(1, h / 2);
            bmp = Bitmap.createBitmap(sw, sh, Bitmap.Config.ARGB_8888);
            Canvas c = new Canvas(bmp);
            c.scale((float) sw / w, (float) sh / h);
            targetView.draw(c);
        } catch (Throwable ignored) {
            return;
        }

        NexogramBlackHoleOverlay overlay = new NexogramBlackHoleOverlay(activity, bmp, ox, oy, w, h);
        root.addView(overlay, new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
        ));
        overlay.start();
    }

    private void start() {
        ValueAnimator anim = ValueAnimator.ofFloat(0f, 1f);
        anim.setDuration(560);
        anim.setInterpolator(new PathInterpolator(0.2f, 0.0f, 0.1f, 1.0f));
        anim.addUpdateListener(a -> {
            progress = (float) a.getAnimatedValue();
            invalidate();
        });
        anim.addListener(new AnimatorListenerAdapter() {
            @Override
            public void onAnimationEnd(Animator animation) {
                cleanup();
            }

            @Override
            public void onAnimationCancel(Animator animation) {
                cleanup();
            }
        });
        anim.start();
    }

    private void cleanup() {
        ViewGroup parent = (ViewGroup) getParent();
        if (parent != null) {
            parent.removeView(this);
        }
        if (snapshot != null && !snapshot.isRecycled()) {
            snapshot.recycle();
        }
    }

    @Override
    protected void onDraw(@NonNull Canvas canvas) {
        super.onDraw(canvas);
        if (snapshot == null || snapshot.isRecycled()) return;

        canvas.save();
        canvas.translate(originX, originY);

        if (runtimeShader != null) {
            runtimeShader.setFloatUniform("u_res", (float) viewW, (float) viewH);
            runtimeShader.setFloatUniform("u_center", viewW * 0.5f, viewH * 0.5f);
            runtimeShader.setFloatUniform("u_progress", progress);
            canvas.drawRect(0, 0, viewW, viewH, shaderPaint);
        } else {
            float scale = Math.max(0.02f, 1f - progress * 0.96f);
            float cx = viewW * 0.5f;
            float cy = viewH * 0.5f;
            fallbackPaint.setAlpha((int) ((1f - progress) * 255));
            canvas.save();
            canvas.translate(cx, cy);
            canvas.rotate(progress * 260f);
            canvas.scale(scale, scale);
            canvas.translate(-cx, -cy);
            Matrix m = new Matrix();
            m.setScale((float) viewW / snapshot.getWidth(), (float) viewH / snapshot.getHeight());
            canvas.drawBitmap(snapshot, m, fallbackPaint);
            canvas.restore();

            float holeR = Math.min(viewW, viewH) * 0.36f * (0.2f + 0.8f * progress);
            if (holeR > 2f) {
                RadialGradient rg = new RadialGradient(
                        cx, cy, holeR,
                        new int[]{0xFF000000, 0xCC000000, 0x997C3AED, 0x0038BDF8},
                        new float[]{0f, 0.55f, 0.78f, 1f},
                        Shader.TileMode.CLAMP
                );
                holePaint.setShader(rg);
                holePaint.setAlpha((int) ((1f - Math.max(0f, (progress - 0.65f) / 0.35f)) * 255));
                canvas.drawCircle(cx, cy, holeR, holePaint);
            }
        }
        canvas.restore();
    }
}
