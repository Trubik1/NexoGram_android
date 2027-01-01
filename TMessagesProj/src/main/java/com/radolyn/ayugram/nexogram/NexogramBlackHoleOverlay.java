package com.radolyn.ayugram.nexogram;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.ValueAnimator;
import android.app.Activity;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Shader;
import android.view.View;
import android.view.ViewGroup;
import android.view.animation.LinearInterpolator;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * Multi-style message deletion overlay for Nexogram:
 * 1. Thanos Snap (pixel dust wave)
 * 2. Crystal Shatter (randomized triangular shards + configurable count)
 * 3. Sticker Peel (diagonal corner peel with cast shadow and fold highlight)
 * 4. Pixel Blocks (square tile explosion)
 * 5. Gravity Sand (bottom-to-top gravity sand crumble)
 */
public class NexogramBlackHoleOverlay extends View {

    private final int style;
    private final Bitmap snapshot;
    private final float originX;
    private final float originY;
    private final int viewW;
    private final int viewH;
    private final float density;

    // Non-transparent bounding box in view-local coordinates
    private final float contentLeft;
    private final float contentTop;
    private final float contentW;
    private final float contentH;

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private final Paint rectPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint linePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF dstRect = new RectF();
    private final Path clipPath = new Path();
    private final Matrix drawMatrix = new Matrix();

    private NexogramDeleteRenderer renderer;
    private Bitmap bubble;
    private float progress = 0f;

    // Style 1 & 5: Dust / Sand particles
    private static final class DustGrain {
        float x, y, vx, vy, size, delay, life, phase;
        int r, g, b, a;
    }
    private List<DustGrain> grains;

    // Style 2: Shatter shards
    private static final class Shard {
        float x0, y0, x1, y1, x2, y2;
        float cx, cy, vx, vy, vr, tiltFreq, delay, glint;
        final Path path = new Path();
    }
    private List<Shard> shards;

    // Style 3: Sticker peel
    private Bitmap peelBackBitmap;
    private float peelMinProj, peelMaxProj, peelNx, peelNy, peelTx, peelTy;

    // Style 4: Pixel blocks
    private static final class Block {
        int col, row;
        float cx, cy, vx, vy, vr, delay;
    }
    private List<Block> blocks;
    private int blockCols, blockRows;
    private float blockCw, blockCh, blockSrcW, blockSrcH;

    private NexogramBlackHoleOverlay(
            Context context,
            int style,
            Bitmap snapshot,
            float ox,
            float oy,
            int vw,
            int vh
    ) {
        super(context);
        this.style = style;
        this.snapshot = snapshot;
        this.originX = ox;
        this.originY = oy;
        this.viewW = vw;
        this.viewH = vh;
        this.density = context.getResources().getDisplayMetrics().density;
        setLayerType(LAYER_TYPE_HARDWARE, null);

        float[] bounds = computeContentBounds(snapshot, vw, vh);
        this.contentLeft = bounds[0];
        this.contentTop = bounds[1];
        this.contentW = Math.max(16f, bounds[2]);
        this.contentH = Math.max(16f, bounds[3]);

        initEffect();
    }

    private static float[] computeContentBounds(Bitmap bmp, int vw, int vh) {
        int bw = bmp.getWidth();
        int bh = bmp.getHeight();
        int[] px = new int[bw * bh];
        bmp.getPixels(px, 0, bw, 0, 0, bw, bh);

        int minX = bw, minY = bh, maxX = -1, maxY = -1;
        for (int y = 0; y < bh; y++) {
            int rowOff = y * bw;
            for (int x = 0; x < bw; x++) {
                int a = (px[rowOff + x] >>> 24) & 0xFF;
                if (a > 20) {
                    if (x < minX) minX = x;
                    if (x > maxX) maxX = x;
                    if (y < minY) minY = y;
                    if (y > maxY) maxY = y;
                }
            }
        }
        if (maxX < minX || maxY < minY) {
            return new float[]{0f, 0f, vw, vh};
        }
        float sx = (float) vw / bw;
        float sy = (float) vh / bh;
        return new float[]{
                minX * sx,
                minY * sy,
                (maxX - minX + 1) * sx,
                (maxY - minY + 1) * sy
        };
    }

    private void initEffect() {
        if (NexogramDeleteMotion.supports(style)) {
            int w = snapshot.getWidth(), h = snapshot.getHeight();
            int x = Math.round(contentLeft * w / viewW), y = Math.round(contentTop * h / viewH);
            bubble = Bitmap.createBitmap(snapshot, x, y,
                    Math.min(w - x, Math.round(contentW * w / viewW)),
                    Math.min(h - y, Math.round(contentH * h / viewH)));
            renderer = new NexogramDeleteRenderer();
            return;
        }
        switch (style) {
            case NexogramConfig.DELETE_ANIM_THANOS:
                initThanos();
                break;
            case NexogramConfig.DELETE_ANIM_SHATTER:
                initShatter(NexogramConfig.getDeleteShatterCount());
                break;
            case NexogramConfig.DELETE_ANIM_PEEL:
                initPeel();
                break;
            case NexogramConfig.DELETE_ANIM_BLOCKS:
                initBlocks();
                break;
            case NexogramConfig.DELETE_ANIM_SAND:
                initSand();
                break;
        }
    }

    private void initThanos() {
        int bw = snapshot.getWidth();
        int bh = snapshot.getHeight();
        int[] px = new int[bw * bh];
        snapshot.getPixels(px, 0, bw, 0, 0, bw, bh);

        float sx = (float) viewW / bw;
        float sy = (float) viewH / bh;
        int step = Math.max(2, Math.round(Math.max(bw, bh) / 72f));
        grains = new ArrayList<>(1200);
        Random rnd = new Random();

        for (int y = 0; y < bh; y += step) {
            int rowOff = y * bw;
            for (int x = 0; x < bw; x += step) {
                int col = px[rowOff + x];
                int a = (col >>> 24) & 0xFF;
                if (a < 28) continue;

                float vxLocal = x * sx;
                float vyLocal = y * sy;
                float normX = Math.max(0f, Math.min(1f, (vxLocal - contentLeft) / contentW));
                double angle = -0.45 + (rnd.nextDouble() - 0.5) * 1.15;
                float speed = (48f + rnd.nextFloat() * 120f) * density;

                DustGrain g = new DustGrain();
                g.x = originX + vxLocal;
                g.y = originY + vyLocal;
                g.vx = (float) (Math.cos(angle) * speed);
                g.vy = (float) (Math.sin(angle) * speed) - (18f + rnd.nextFloat() * 26f) * density;
                g.r = (col >>> 16) & 0xFF;
                g.g = (col >>> 8) & 0xFF;
                g.b = col & 0xFF;
                g.a = a;
                g.size = (1.6f + rnd.nextFloat() * 1.5f) * density;
                g.delay = normX * 0.36f + rnd.nextFloat() * 0.14f;
                g.life = 0.44f + rnd.nextFloat() * 0.44f;
                g.phase = rnd.nextFloat() * (float) (Math.PI * 2);
                grains.add(g);
            }
        }
    }

    private void initShatter(int targetCount) {
        int target = Math.max(8, Math.min(140, targetCount));
        float aspect = contentW / Math.max(1f, contentH);
        int baseCells = Math.max(4, Math.round(target * 0.34f));
        int rows = Math.max(2, Math.round((float) Math.sqrt(baseCells / aspect)));
        int cols = Math.max(2, Math.round((float) baseCells / rows));

        Random rnd = new Random();
        float[][] px = new float[rows + 1][cols + 1];
        float[][] py = new float[rows + 1][cols + 1];
        for (int r = 0; r <= rows; r++) {
            for (int c = 0; c <= cols; c++) {
                float x = contentLeft + ((float) c / cols) * contentW;
                float y = contentTop + ((float) r / rows) * contentH;
                if (c > 0 && c < cols) {
                    x += (rnd.nextFloat() - 0.5f) * (contentW / cols) * 0.86f;
                }
                if (r > 0 && r < rows) {
                    y += (rnd.nextFloat() - 0.5f) * (contentH / rows) * 0.86f;
                }
                px[r][c] = x;
                py[r][c] = y;
            }
        }

        List<float[]> tris = new ArrayList<>(target + 8);
        for (int r = 0; r < rows; r++) {
            for (int c = 0; c < cols; c++) {
                float ax = px[r][c], ay = py[r][c];
                float bx = px[r][c + 1], by = py[r][c + 1];
                float cx = px[r + 1][c + 1], cy = py[r + 1][c + 1];
                float dx = px[r + 1][c], dy = py[r + 1][c];
                if (rnd.nextBoolean()) {
                    tris.add(new float[]{ax, ay, bx, by, cx, cy});
                    tris.add(new float[]{ax, ay, cx, cy, dx, dy});
                } else {
                    tris.add(new float[]{ax, ay, bx, by, dx, dy});
                    tris.add(new float[]{bx, by, cx, cy, dx, dy});
                }
            }
        }

        int guard = 0;
        float minArea = 22f * density * density;
        while (tris.size() < target && guard < 400) {
            guard++;
            int idx = rnd.nextInt(tris.size());
            float[] t = tris.get(idx);
            float area = Math.abs((t[2] - t[0]) * (t[5] - t[1]) - (t[4] - t[0]) * (t[3] - t[1])) * 0.5f;
            if (area < minArea && guard < 250) continue;

            float l01 = (float) Math.hypot(t[2] - t[0], t[3] - t[1]);
            float l12 = (float) Math.hypot(t[4] - t[2], t[5] - t[3]);
            float l20 = (float) Math.hypot(t[0] - t[4], t[1] - t[5]);

            float pAx, pAy, pBx, pBy, pOx, pOy;
            if (l01 >= l12 && l01 >= l20) {
                pAx = t[0]; pAy = t[1]; pBx = t[2]; pBy = t[3]; pOx = t[4]; pOy = t[5];
            } else if (l12 >= l01 && l12 >= l20) {
                pAx = t[2]; pAy = t[3]; pBx = t[4]; pBy = t[5]; pOx = t[0]; pOy = t[1];
            } else {
                pAx = t[4]; pAy = t[5]; pBx = t[0]; pBy = t[1]; pOx = t[2]; pOy = t[3];
            }

            float ratio = 0.28f + rnd.nextFloat() * 0.44f;
            float sx = pAx + (pBx - pAx) * ratio;
            float sy = pAy + (pBy - pAy) * ratio;
            tris.set(idx, new float[]{pAx, pAy, sx, sy, pOx, pOy});
            tris.add(new float[]{sx, sy, pBx, pBy, pOx, pOy});
        }

        float blastOriginX = originX + contentLeft + contentW * 0.5f;
        float blastOriginY = originY + contentTop + contentH * 0.5f;
        shards = new ArrayList<>(tris.size());

        for (float[] t : tris) {
            Shard s = new Shard();
            s.x0 = t[0]; s.y0 = t[1];
            s.x1 = t[2]; s.y1 = t[3];
            s.x2 = t[4]; s.y2 = t[5];
            s.cx = (s.x0 + s.x1 + s.x2) / 3f;
            s.cy = (s.y0 + s.y1 + s.y2) / 3f;
            s.path.moveTo(s.x0 - s.cx, s.y0 - s.cy);
            s.path.lineTo(s.x1 - s.cx, s.y1 - s.cy);
            s.path.lineTo(s.x2 - s.cx, s.y2 - s.cy);
            s.path.close();

            float dx = (originX + s.cx) - blastOriginX;
            float dy = (originY + s.cy) - blastOriginY;
            float dist = Math.max(8f * density, (float) Math.hypot(dx, dy));
            float blast = (90f + (1f - Math.min(1f, dist / (220f * density))) * 135f + rnd.nextFloat() * 45f) * density;
            s.vx = (dx / dist) * blast + (rnd.nextFloat() - 0.5f) * 65f * density;
            s.vy = (dy / dist) * blast - 45f * density + (rnd.nextFloat() - 0.5f) * 55f * density;
            s.vr = (rnd.nextFloat() - 0.5f) * 480f;
            s.tiltFreq = 2f + rnd.nextFloat() * 4f;
            s.delay = Math.min(0.15f, dist / (1450f * density)) + rnd.nextFloat() * 0.03f;
            s.glint = 0.25f + rnd.nextFloat() * 0.6f;
            shards.add(s);
        }
    }

    private void initPeel() {
        float len = Math.max(1f, (float) Math.hypot(contentW, contentH));
        peelNx = -contentW / len;
        peelNy = -contentH / len;
        peelTx = -peelNy;
        peelTy = peelNx;

        float[] cx = {
                originX + contentLeft,
                originX + contentLeft + contentW,
                originX + contentLeft + contentW,
                originX + contentLeft
        };
        float[] cy = {
                originY + contentTop,
                originY + contentTop,
                originY + contentTop + contentH,
                originY + contentTop + contentH
        };
        peelMinProj = Float.MAX_VALUE;
        peelMaxProj = -Float.MAX_VALUE;
        for (int i = 0; i < 4; i++) {
            float d = cx[i] * peelNx + cy[i] * peelNy;
            if (d < peelMinProj) peelMinProj = d;
            if (d > peelMaxProj) peelMaxProj = d;
        }

        // Create frosted backside bitmap preserving bubble alpha
        int bw = snapshot.getWidth();
        int bh = snapshot.getHeight();
        peelBackBitmap = Bitmap.createBitmap(bw, bh, Bitmap.Config.ARGB_8888);
        Canvas bc = new Canvas(peelBackBitmap);
        bc.drawBitmap(snapshot, 0f, 0f, null);
        Paint tint = new Paint(Paint.ANTI_ALIAS_FLAG);
        tint.setXfermode(new android.graphics.PorterDuffXfermode(android.graphics.PorterDuff.Mode.SRC_ATOP));
        tint.setShader(new LinearGradient(
                0f, 0f, bw, bh,
                new int[]{0xE0DBEAFE, 0xD293C5FD, 0xDC6366F1},
                null,
                Shader.TileMode.CLAMP
        ));
        bc.drawRect(0f, 0f, bw, bh, tint);
    }

    private void initBlocks() {
        float tilePx = 11f * density;
        blockCols = Math.max(4, Math.round(contentW / tilePx));
        blockRows = Math.max(3, Math.round(contentH / tilePx));
        blockCw = contentW / blockCols;
        blockCh = contentH / blockRows;

        float scaleX = (float) snapshot.getWidth() / viewW;
        float scaleY = (float) snapshot.getHeight() / viewH;
        blockSrcW = (contentW * scaleX) / blockCols;
        blockSrcH = (contentH * scaleY) / blockRows;

        float blastOriginX = originX + contentLeft + contentW * 0.5f;
        float blastOriginY = originY + contentTop + contentH * 0.5f;
        Random rnd = new Random();
        blocks = new ArrayList<>(blockCols * blockRows);

        for (int r = 0; r < blockRows; r++) {
            for (int c = 0; c < blockCols; c++) {
                Block b = new Block();
                b.col = c;
                b.row = r;
                b.cx = contentLeft + (c + 0.5f) * blockCw;
                b.cy = contentTop + (r + 0.5f) * blockCh;
                float dx = (originX + b.cx) - blastOriginX;
                float dy = (originY + b.cy) - blastOriginY;
                float dist = Math.max(8f * density, (float) Math.hypot(dx, dy));
                float blast = (75f + (1f - Math.min(1f, dist / (210f * density))) * 115f + rnd.nextFloat() * 45f) * density;
                b.vx = (dx / dist) * blast + (rnd.nextFloat() - 0.5f) * 40f * density;
                b.vy = (dy / dist) * blast - 35f * density + (rnd.nextFloat() - 0.5f) * 35f * density;
                b.vr = (rnd.nextFloat() - 0.5f) * 420f;
                b.delay = Math.min(0.18f, dist / (1200f * density)) + rnd.nextFloat() * 0.04f;
                blocks.add(b);
            }
        }
    }

    private void initSand() {
        int bw = snapshot.getWidth();
        int bh = snapshot.getHeight();
        int[] px = new int[bw * bh];
        snapshot.getPixels(px, 0, bw, 0, 0, bw, bh);

        float sx = (float) viewW / bw;
        float sy = (float) viewH / bh;
        int step = Math.max(2, Math.round(Math.max(bw, bh) / 72f));
        grains = new ArrayList<>(1200);
        Random rnd = new Random();

        for (int y = 0; y < bh; y += step) {
            int rowOff = y * bw;
            for (int x = 0; x < bw; x += step) {
                int col = px[rowOff + x];
                int a = (col >>> 24) & 0xFF;
                if (a < 28) continue;

                float vxLocal = x * sx;
                float vyLocal = y * sy;
                float fromBottom = 1f - Math.max(0f, Math.min(1f, (vyLocal - contentTop) / contentH));

                DustGrain g = new DustGrain();
                g.x = originX + vxLocal;
                g.y = originY + vyLocal;
                g.vx = (rnd.nextFloat() - 0.5f) * 32f * density;
                g.vy = (15f + rnd.nextFloat() * 35f) * density;
                g.r = (col >>> 16) & 0xFF;
                g.g = (col >>> 8) & 0xFF;
                g.b = col & 0xFF;
                g.a = a;
                g.size = (1.6f + rnd.nextFloat() * 1.4f) * density;
                g.delay = fromBottom * 0.42f + rnd.nextFloat() * 0.12f;
                g.life = 0.42f + rnd.nextFloat() * 0.35f;
                grains.add(g);
            }
        }
    }

    public static void triggerForView(Activity activity, View targetView) {
        if (activity == null || targetView == null || activity.isFinishing() || activity.isDestroyed()) return;
        int style = NexogramConfig.getDeleteAnimationStyle();
        if (style == NexogramConfig.DELETE_ANIM_OFF || !NexogramChoiceChip.motionEnabled()) return;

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

        NexogramBlackHoleOverlay overlay = new NexogramBlackHoleOverlay(activity, style, bmp, ox, oy, w, h);
        root.addView(overlay, new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
        ));
        overlay.start();
    }

    private void start() {
        long duration = NexogramDeleteMotion.duration(style, NexogramConfig.getDeleteAnimationSpeed());
        ValueAnimator anim = ValueAnimator.ofFloat(0f, 1f);
        anim.setDuration(duration);
        anim.setInterpolator(new LinearInterpolator());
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
        if (bubble != null && bubble != snapshot && !bubble.isRecycled()) bubble.recycle();
        if (snapshot != null && !snapshot.isRecycled()) {
            snapshot.recycle();
        }
        if (peelBackBitmap != null && !peelBackBitmap.isRecycled()) {
            peelBackBitmap.recycle();
        }
    }

    @Override
    protected void onDraw(Canvas canvas) {
        if (snapshot == null || snapshot.isRecycled()) return;
        if (renderer != null) {
            renderer.draw(canvas, bubble, style, progress, originX + contentLeft, originY + contentTop,
                    contentW, contentH, density, contentLeft + contentW / 2 < viewW / 2f);
            return;
        }
        switch (style) {
            case NexogramConfig.DELETE_ANIM_THANOS:
                drawThanos(canvas);
                break;
            case NexogramConfig.DELETE_ANIM_SHATTER:
                drawShatter(canvas);
                break;
            case NexogramConfig.DELETE_ANIM_PEEL:
                drawPeel(canvas);
                break;
            case NexogramConfig.DELETE_ANIM_BLOCKS:
                drawBlocks(canvas);
                break;
            case NexogramConfig.DELETE_ANIM_SAND:
                drawSand(canvas);
                break;
        }
    }

    private void drawThanos(Canvas canvas) {
        float t = progress;
        float wipeX = t * 1.35f;
        if (wipeX < 1.02f) {
            float keepLeft = originX + contentLeft + wipeX * contentW;
            canvas.save();
            canvas.clipRect(keepLeft, originY, originX + viewW, originY + viewH);
            paint.setAlpha(Math.max(0, Math.round(255 * Math.max(0f, 1f - t * 1.55f))));
            dstRect.set(originX, originY, originX + viewW, originY + viewH);
            canvas.drawBitmap(snapshot, null, dstRect, paint);
            canvas.restore();
        }

        if (grains == null) return;
        for (int i = 0; i < grains.size(); i++) {
            DustGrain g = grains.get(i);
            if (t < g.delay) continue;
            float lt = (t - g.delay) / g.life;
            if (lt >= 1f) continue;

            float ease = 1f - (float) Math.pow(1f - lt, 2.2);
            float swirl = (float) Math.sin(lt * 7f + g.phase) * 8f * density * lt;
            float px = g.x + g.vx * ease * 0.95f;
            float py = g.y + g.vy * ease * 0.95f + swirl;
            int alpha = Math.max(0, Math.round(g.a * (1f - lt * lt)));
            float sz = g.size * (1f - lt * 0.35f);

            rectPaint.setColor(Color.argb(alpha, g.r, g.g, g.b));
            canvas.drawRect(px, py, px + sz, py + sz, rectPaint);
        }
    }

    private void drawShatter(Canvas canvas) {
        if (shards == null) return;
        float t = progress;
        float sx = (float) viewW / snapshot.getWidth();
        float sy = (float) viewH / snapshot.getHeight();

        // Brief crack flash at start
        if (t < 0.14f) {
            float flash = 1f - t / 0.14f;
            linePaint.setStyle(Paint.Style.STROKE);
            linePaint.setStrokeWidth(1.2f * density);
            linePaint.setColor(Color.argb(Math.round(flash * 180f), 186, 230, 253));
            for (int i = 0; i < shards.size(); i++) {
                Shard s = shards.get(i);
                canvas.save();
                canvas.translate(originX + s.cx, originY + s.cy);
                canvas.drawPath(s.path, linePaint);
                canvas.restore();
            }
        }

        for (int i = 0; i < shards.size(); i++) {
            Shard s = shards.get(i);
            float lt = Math.max(0f, (t - s.delay) / (1f - s.delay));
            if (lt >= 1f) continue;

            float dt = lt * 0.9f;
            float tx = originX + s.cx + s.vx * dt;
            float ty = originY + s.cy + s.vy * dt + 205f * density * dt * dt;
            float rot = s.vr * dt;
            float scale = 1f - lt * 0.22f;
            float flip = 0.65f + 0.35f * (float) Math.cos(lt * s.tiltFreq * Math.PI);
            int alpha = Math.max(0, Math.round(255f * (1f - (float) Math.pow(lt, 1.85))));

            canvas.save();
            canvas.translate(tx, ty);
            canvas.rotate(rot);
            canvas.scale(scale, scale * flip);
            canvas.clipPath(s.path);

            paint.setAlpha(alpha);
            drawMatrix.reset();
            drawMatrix.setScale(sx, sy);
            drawMatrix.postTranslate(-s.cx, -s.cy);
            canvas.drawBitmap(snapshot, drawMatrix, paint);

            linePaint.setStyle(Paint.Style.STROKE);
            linePaint.setStrokeWidth(0.9f * density);
            linePaint.setColor(Color.argb(Math.round(s.glint * (1f - lt) * 255f), 186, 230, 253));
            canvas.drawPath(s.path, linePaint);
            canvas.restore();
        }
    }

    private void drawPeel(Canvas canvas) {
        if (peelBackBitmap == null || peelBackBitmap.isRecycled()) return;
        float rawT = progress;
        float ease = rawT < 0.5f
                ? 2f * rawT * rawT
                : 1f - (float) Math.pow(-2f * rawT + 2f, 2) / 2f;

        float foldD = peelMinProj + (peelMaxProj - peelMinProj) * ease;
        float fx = foldD * peelNx;
        float fy = foldD * peelNy;
        float span = Math.max(contentW, contentH) * 3f;
        float fadeOut = rawT > 0.72f ? Math.max(0f, 1f - (rawT - 0.72f) / 0.28f) : 1f;
        int alpha = Math.round(255f * fadeOut);

        // 1. Unpeeled region
        canvas.save();
        clipPath.reset();
        clipPath.moveTo(fx - peelTx * span, fy - peelTy * span);
        clipPath.lineTo(fx + peelTx * span, fy + peelTy * span);
        clipPath.lineTo(fx + peelTx * span + peelNx * span, fy + peelTy * span + peelNy * span);
        clipPath.lineTo(fx - peelTx * span + peelNx * span, fy - peelTy * span + peelNy * span);
        clipPath.close();
        canvas.clipPath(clipPath);

        paint.setAlpha(alpha);
        dstRect.set(originX, originY, originX + viewW, originY + viewH);
        canvas.drawBitmap(snapshot, null, dstRect, paint);

        // Cast shadow along crease
        rectPaint.setShader(new LinearGradient(
                fx, fy, fx + peelNx * 22f * density, fy + peelNy * 22f * density,
                Color.argb(Math.round(120f * fadeOut), 2, 6, 23),
                0x00020617,
                Shader.TileMode.CLAMP
        ));
        canvas.drawRect(originX + contentLeft - 8f, originY + contentTop - 8f,
                originX + contentLeft + contentW + 8f, originY + contentTop + contentH + 8f, rectPaint);
        rectPaint.setShader(null);
        canvas.restore();

        // 2. Peeled-back flap reflected across fold line
        canvas.save();
        float a = 1f - 2f * peelNx * peelNx;
        float b = -2f * peelNx * peelNy;
        float d = 1f - 2f * peelNy * peelNy;
        float e = 2f * foldD * peelNx;
        float f = 2f * foldD * peelNy;
        drawMatrix.setValues(new float[]{
                a, b, e,
                b, d, f,
                0f, 0f, 1f
        });
        canvas.concat(drawMatrix);

        clipPath.reset();
        clipPath.moveTo(fx - peelTx * span, fy - peelTy * span);
        clipPath.lineTo(fx + peelTx * span, fy + peelTy * span);
        clipPath.lineTo(fx + peelTx * span - peelNx * span, fy + peelTy * span - peelNy * span);
        clipPath.lineTo(fx - peelTx * span - peelNx * span, fy - peelTy * span - peelNy * span);
        clipPath.close();
        canvas.clipPath(clipPath);

        paint.setAlpha(alpha);
        canvas.drawBitmap(peelBackBitmap, null, dstRect, paint);
        canvas.restore();

        // 3. Crease specular highlight
        float creaseAlpha = (float) Math.sin(rawT * Math.PI) * 0.72f * fadeOut;
        if (creaseAlpha > 0.02f) {
            canvas.save();
            canvas.clipRect(
                    originX + contentLeft - 4f, originY + contentTop - 4f,
                    originX + contentLeft + contentW + 4f, originY + contentTop + contentH + 4f
            );
            linePaint.setStyle(Paint.Style.STROKE);
            linePaint.setStrokeWidth(3f * density);
            linePaint.setColor(Color.argb(Math.round(creaseAlpha * 255f), 255, 255, 255));
            canvas.drawLine(fx - peelTx * span, fy - peelTy * span, fx + peelTx * span, fy + peelTy * span, linePaint);
            canvas.restore();
        }
    }

    private void drawBlocks(Canvas canvas) {
        if (blocks == null) return;
        float t = progress;
        float scaleX = (float) viewW / snapshot.getWidth();
        float scaleY = (float) viewH / snapshot.getHeight();
        float contentSrcLeft = contentLeft / scaleX;
        float contentSrcTop = contentTop / scaleY;

        for (int i = 0; i < blocks.size(); i++) {
            Block b = blocks.get(i);
            float lt = Math.max(0f, (t - b.delay) / (1f - b.delay));
            if (lt >= 1f) continue;

            float dt = lt * 0.85f;
            float tx = originX + b.cx + b.vx * dt;
            float ty = originY + b.cy + b.vy * dt + 170f * density * dt * dt;
            float rot = b.vr * dt;
            float sc = Math.max(0f, 1f - (float) Math.pow(lt, 1.4) * 0.85f);
            int alpha = Math.max(0, Math.round(255f * (1f - (float) Math.pow(lt, 1.9))));

            canvas.save();
            canvas.translate(tx, ty);
            canvas.rotate(rot);
            canvas.scale(sc, sc);
            canvas.clipRect(-blockCw * 0.5f, -blockCh * 0.5f, blockCw * 0.5f, blockCh * 0.5f);

            paint.setAlpha(alpha);
            drawMatrix.reset();
            drawMatrix.setScale(scaleX, scaleY);
            drawMatrix.postTranslate(-(b.cx), -(b.cy));
            canvas.drawBitmap(snapshot, drawMatrix, paint);
            canvas.restore();
        }
    }

    private void drawSand(Canvas canvas) {
        float t = progress;
        float cutNorm = Math.min(1.05f, t * 2.15f);
        if (cutNorm < 1f) {
            float keepH = contentH * (1f - cutNorm);
            if (keepH > 1f) {
                canvas.save();
                canvas.clipRect(originX, originY, originX + viewW, originY + contentTop + keepH);
                paint.setAlpha(255);
                dstRect.set(originX, originY, originX + viewW, originY + viewH);
                canvas.drawBitmap(snapshot, null, dstRect, paint);
                canvas.restore();
            }
        }

        if (grains == null) return;
        for (int i = 0; i < grains.size(); i++) {
            DustGrain g = grains.get(i);
            if (t < g.delay) continue;
            float lt = (t - g.delay) / g.life;
            if (lt >= 1f) continue;

            float px = g.x + g.vx * lt;
            float py = g.y + g.vy * lt + 185f * density * lt * lt;
            int alpha = Math.max(0, Math.round(g.a * (1f - (float) Math.pow(lt, 1.8))));
            float sz = g.size * (1f - lt * 0.25f);

            rectPaint.setColor(Color.argb(alpha, g.r, g.g, g.b));
            canvas.drawRect(px, py, px + sz, py + sz, rectPaint);
        }
    }
}
