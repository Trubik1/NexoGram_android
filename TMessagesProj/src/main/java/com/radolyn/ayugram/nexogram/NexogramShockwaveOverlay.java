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
import android.view.animation.PathInterpolator;

import androidx.annotation.NonNull;

/**
 * Full-screen Liquid Glass shockwave overlay triggered when toggling Ghost Mode.
 * Combines a physical UI mini-collapse/rebound toward the anchor button with a
 * PixelCopy-backed AGSL convex glass lens wave on API 33+.
 */
public class NexogramShockwaveOverlay extends View {

    private static final String AGSL_SRC =
            "uniform shader u_tex;\n" +
            "uniform float2 u_res;\n" +
            "uniform float2 u_center;\n" +
            "uniform float u_radius;\n" +
            "uniform float u_progress;\n" +
            "uniform float3 u_tint;\n" +
            "uniform float3 u_rim;\n" +
            "half4 main(float2 fragCoord) {\n" +
            "    float minDim = min(u_res.x, u_res.y);\n" +
            "    float2 uv = fragCoord / u_res;\n" +
            "    float2 delta = (fragCoord - u_center) / minDim;\n" +
            "    float dist = length(delta);\n" +
            "    float thickness = 0.42;\n" +
            "    float band = dist - u_radius;\n" +
            "    float norm = band / thickness;\n" +
            "    float fadeIn = smoothstep(0.0, 0.09, u_progress);\n" +
            "    float fadeOut = 1.0 - smoothstep(0.72, 1.0, u_progress);\n" +
            "    float fade = fadeIn * fadeOut;\n" +
            "    if (norm >= 1.0 || fade <= 0.001) {\n" +
            "        return half4(0.0);\n" +
            "    }\n" +
            "    if (norm <= -1.0) {\n" +
            "        float trail = 0.07 * fade * (1.0 - smoothstep(-1.0, -2.5, norm));\n" +
            "        if (trail <= 0.002) return half4(0.0);\n" +
            "        return half4(half3(u_tint) * half(trail), half(trail));\n" +
            "    }\n" +
            "    float env = cos(norm * 1.5707963);\n" +
            "    env = env * env;\n" +
            "    float alpha = env * fade;\n" +
            "    float centerSoft = smoothstep(0.0, 0.06, dist);\n" +
            "    float2 dir = dist > 0.0001 ? delta / dist : float2(0.0, 0.0);\n" +
            "    float slope = sin(norm * 3.1415926);\n" +
            "    float2 lensShift = dir * ((slope * 0.11 + env * 0.055) * fade * centerSoft);\n" +
            "    float2 ca = dir * (0.022 * abs(slope) * env * fade * centerSoft);\n" +
            "    float2 baseUv = clamp(uv - lensShift, 0.001, 0.999);\n" +
            "    float2 rUv = clamp(baseUv + ca, 0.001, 0.999);\n" +
            "    float2 bUv = clamp(baseUv - ca, 0.001, 0.999);\n" +
            "    float2 px = baseUv * u_res;\n" +
            "    half3 c0 = u_tex.eval(px).rgb;\n" +
            "    half3 c1 = u_tex.eval(clamp(px + float2(3.0, 0.0), float2(1.0), u_res - 1.0)).rgb;\n" +
            "    half3 c2 = u_tex.eval(clamp(px - float2(3.0, 0.0), float2(1.0), u_res - 1.0)).rgb;\n" +
            "    half3 c3 = u_tex.eval(clamp(px + float2(0.0, 3.0), float2(1.0), u_res - 1.0)).rgb;\n" +
            "    half3 c4 = u_tex.eval(clamp(px - float2(0.0, 3.0), float2(1.0), u_res - 1.0)).rgb;\n" +
            "    half3 soft = (c0 * 4.0 + c1 + c2 + c3 + c4) / 8.0;\n" +
            "    half r = mix(soft.r, u_tex.eval(rUv * u_res).r, 0.80);\n" +
            "    half b = mix(soft.b, u_tex.eval(bUv * u_res).b, 0.80);\n" +
            "    half3 refracted = half3(r, soft.g, b);\n" +
            "    float outerSpec = pow(max(0.0, slope), 3.0) * 0.42 * fade * centerSoft;\n" +
            "    float innerSpec = pow(max(0.0, -slope), 3.0) * 0.20 * fade * centerSoft;\n" +
            "    half3 glass = refracted * 1.08 + half3(u_tint) * half(0.10 * alpha) + half3(u_rim) * half(outerSpec + innerSpec);\n" +
            "    float outAlpha = clamp(alpha * 0.96 + outerSpec * 0.55, 0.0, 1.0);\n" +
            "    return half4(glass * half(outAlpha), half(outAlpha));\n" +
            "}\n";

    private final float centerX;
    private final float centerY;
    private final boolean activating;
    private final Bitmap snapshot;
    private final View targetView;
    private final Paint agslPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint ringPaint = new Paint(Paint.ANTI_ALIAS_FLAG);

    private RuntimeShader runtimeShader;
    private ValueAnimator animator;
    private float progress = 0f;

    private NexogramShockwaveOverlay(Context context, float cx, float cy, boolean activating, Bitmap snapshot, View targetView, int viewW, int viewH) {
        super(context);
        this.centerX = cx;
        this.centerY = cy;
        this.activating = activating;
        this.snapshot = snapshot;
        this.targetView = targetView;
        setLayerType(LAYER_TYPE_HARDWARE, null);

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && snapshot != null) {
            try {
                runtimeShader = new RuntimeShader(AGSL_SRC);
                BitmapShader bs = new BitmapShader(snapshot, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP);
                if (snapshot.getWidth() != viewW || snapshot.getHeight() != viewH) {
                    Matrix matrix = new Matrix();
                    matrix.setScale((float) viewW / snapshot.getWidth(), (float) viewH / snapshot.getHeight());
                    bs.setLocalMatrix(matrix);
                }
                runtimeShader.setInputShader("u_tex", bs);
                agslPaint.setShader(runtimeShader);
            } catch (Throwable ignored) {
                runtimeShader = null;
            }
        }

        ringPaint.setStyle(Paint.Style.STROKE);
    }

    public static void trigger(Activity activity, View anchor, boolean activating) {
        if (activity == null || activity.isFinishing() || activity.isDestroyed()) return;
        ViewGroup root = (ViewGroup) activity.getWindow().getDecorView();
        if (root == null || root.getWidth() <= 0 || root.getHeight() <= 0) return;

        int w = root.getWidth();
        int h = root.getHeight();
        View contentChild = root.getChildCount() > 0 ? root.getChildAt(0) : null;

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
        final float finalCx = cx;
        final float finalCy = cy;

        int sw = Math.max(1, w / 2);
        int sh = Math.max(1, h / 2);
        Bitmap snapshot = null;
        try {
            snapshot = Bitmap.createBitmap(sw, sh, Bitmap.Config.ARGB_8888);
        } catch (Throwable ignored) {
            snapshot = null;
        }

        if (snapshot != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            final Bitmap finalSnap = snapshot;
            try {
                PixelCopy.request(activity.getWindow(), finalSnap, copyResult -> {
                    if (activity.isFinishing() || activity.isDestroyed()) {
                        finalSnap.recycle();
                        return;
                    }
                    if (copyResult != PixelCopy.SUCCESS) {
                        drawFallback(root, finalSnap, sw, sh, w, h);
                    }
                    attachAndStart(root, contentChild, finalCx, finalCy, activating, finalSnap, w, h);
                }, new Handler(Looper.getMainLooper()));
                return;
            } catch (Throwable ignored) {
                drawFallback(root, finalSnap, sw, sh, w, h);
            }
        } else if (snapshot != null) {
            drawFallback(root, snapshot, sw, sh, w, h);
        }

        attachAndStart(root, contentChild, finalCx, finalCy, activating, snapshot, w, h);
    }

    private static void drawFallback(ViewGroup root, Bitmap snapshot, int sw, int sh, int w, int h) {
        try {
            Canvas c = new Canvas(snapshot);
            c.scale((float) sw / w, (float) sh / h);
            root.draw(c);
        } catch (Throwable ignored) {
        }
    }

    private static void attachAndStart(ViewGroup root, View contentChild, float cx, float cy, boolean activating, Bitmap snapshot, int w, int h) {
        NexogramShockwaveOverlay overlay = new NexogramShockwaveOverlay(
                root.getContext(), cx, cy, activating, snapshot, contentChild, w, h
        );
        root.addView(overlay, new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
        ));
        overlay.start();
    }

    private void start() {
        if (targetView != null) {
            targetView.setPivotX(centerX);
            targetView.setPivotY(centerY);
        }

        animator = ValueAnimator.ofFloat(0f, 1f);
        animator.setDuration(1200);
        animator.setInterpolator(new PathInterpolator(0.28f, 0.05f, 0.22f, 1.0f));
        animator.addUpdateListener(anim -> {
            progress = (float) anim.getAnimatedValue();
            applyCollapseScale(progress);
            invalidate();
        });
        animator.addListener(new AnimatorListenerAdapter() {
            @Override
            public void onAnimationEnd(Animator animation) {
                cleanup();
            }

            @Override
            public void onAnimationCancel(Animator animation) {
                cleanup();
            }
        });
        animator.start();
    }

    private void applyCollapseScale(float p) {
        if (targetView == null) return;
        float scale;
        if (p < 0.16f) {
            // Pull UI slightly inward toward the button (mini collapse)
            float t = p / 0.16f;
            float ease = 1f - (1f - t) * (1f - t);
            scale = 1.0f - 0.032f * ease;
        } else if (p < 0.58f) {
            // Elastic rebound outward as the shockwave expands through the UI
            float t = (p - 0.16f) / 0.42f;
            float rebound = (float) Math.sin(t * Math.PI);
            scale = 0.968f + 0.032f * t + 0.008f * rebound;
        } else {
            // Settle cleanly back to 1.0
            float t = Math.min(1f, (p - 0.58f) / 0.22f);
            scale = 1.005f * (1f - t) + 1.0f * t;
            if (p >= 0.80f) scale = 1.0f;
        }
        targetView.setScaleX(scale);
        targetView.setScaleY(scale);
    }

    private void cleanup() {
        if (targetView != null) {
            targetView.setScaleX(1f);
            targetView.setScaleY(1f);
        }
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
        int w = getWidth();
        int h = getHeight();
        if (w <= 0 || h <= 0) return;

        float minDim = Math.min(w, h);
        float maxDist = (float) Math.hypot(Math.max(centerX, w - centerX), Math.max(centerY, h - centerY));
        float maxRadiusNorm = (maxDist / minDim) + 0.42f;
        float radiusNorm = progress * maxRadiusNorm;
        float radiusPx = radiusNorm * minDim;

        if (runtimeShader != null) {
            runtimeShader.setFloatUniform("u_res", (float) w, (float) h);
            runtimeShader.setFloatUniform("u_center", centerX, centerY);
            runtimeShader.setFloatUniform("u_radius", radiusNorm);
            runtimeShader.setFloatUniform("u_progress", progress);
            if (activating) {
                runtimeShader.setFloatUniform("u_tint", 0.35f, 0.65f, 1.0f);
                runtimeShader.setFloatUniform("u_rim", 0.65f, 0.92f, 1.0f);
            } else {
                runtimeShader.setFloatUniform("u_tint", 0.25f, 0.92f, 0.68f);
                runtimeShader.setFloatUniform("u_rim", 0.55f, 1.0f, 0.85f);
            }
            canvas.drawRect(0, 0, w, h, agslPaint);
        }

        // Subtle outer specular edge (main fallback on API < 33)
        float fadeIn = Math.min(1f, progress / 0.09f);
        float fadeOut = 1f - Math.max(0f, (progress - 0.70f) / 0.30f);
        float alphaFade = fadeIn * fadeOut;
        float ringWidth = minDim * (runtimeShader != null ? 0.045f : 0.16f);
        if (radiusPx > 4f && alphaFade > 0.01f) {
            int baseColor = activating ? 0xFF7DD3FC : 0xFF4ADE80;
            int outerColor = activating ? 0xFFA78BFA : 0xFF38BDF8;
            int rimA = Math.min(255, (int) (alphaFade * (runtimeShader != null ? 45 : 175)));
            int midA = Math.min(255, (int) (alphaFade * (runtimeShader != null ? 16 : 85)));
            int cCore = (baseColor & 0x00FFFFFF) | (rimA << 24);
            int cMid = (outerColor & 0x00FFFFFF) | (midA << 24);
            int cEdge = (outerColor & 0x00FFFFFF);

            float rOuter = radiusPx + ringWidth * 0.55f;
            float rInnerStop = Math.max(0f, (radiusPx - ringWidth * 0.55f) / rOuter);
            float rMidStop = Math.min(0.99f, Math.max(rInnerStop + 0.01f, radiusPx / rOuter));
            RadialGradient rg = new RadialGradient(
                    centerX, centerY, rOuter,
                    new int[]{cEdge, cCore, cMid, cEdge},
                    new float[]{rInnerStop, rMidStop, Math.min(0.995f, rMidStop + 0.15f * (1f - rMidStop)), 1f},
                    Shader.TileMode.CLAMP
            );
            ringPaint.setShader(rg);
            ringPaint.setStrokeWidth(ringWidth);
            canvas.drawCircle(centerX, centerY, radiusPx, ringPaint);
        }
    }
}
