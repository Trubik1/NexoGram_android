package com.radolyn.ayugram.nexogram;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Shader;
import android.view.View;
import android.view.animation.LinearInterpolator;

import androidx.annotation.NonNull;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.SharedConfig;
import org.telegram.ui.ActionBar.Theme;

import java.util.Random;

/**
 * Interactive miniature chat-bubble preview demonstrating every Nexogram
 * message deletion animation style right inside the settings picker dialog.
 */
public final class NexogramDeletePreviewView extends View {

    private final Paint bgPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint borderPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint bubblePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint textPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint metaPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint particlePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint peelBackPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint shadowPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF cardRect = new RectF();
    private final RectF bubbleRect = new RectF();
    private final RectF tmpRect = new RectF();
    private final Path clipPath = new Path();
    private final Path shardPath = new Path();

    private int style;
    private int speed = NexogramConfig.getDeleteAnimationSpeed();
    private int duration;
    private final NexogramDeleteRenderer renderer = new NexogramDeleteRenderer();
    private Bitmap sample;
    private float rawProgress = 0f;
    private ValueAnimator animator;
    private int bubbleStart = 0xFF2B8AFF;
    private int bubbleEnd = 0xFF1A65D8;
    private int particleMid = 0xFF93C5FD;
    private int particleLight = 0xFFE2E8F0;
    private int bubbleFg = 0xFFFFFFFF;
    private float bubbleRadDp = 15f;

    // Precomputed deterministic particles for crisp 60 FPS preview without allocations
    private static final int DUST_COUNT = 120;
    private final float[] dustX = new float[DUST_COUNT];
    private final float[] dustY = new float[DUST_COUNT];
    private final float[] dustVx = new float[DUST_COUNT];
    private final float[] dustVy = new float[DUST_COUNT];
    private final float[] dustSize = new float[DUST_COUNT];
    private final float[] dustDelay = new float[DUST_COUNT];
    private final int[] dustTone = new int[DUST_COUNT];

    private static final int SHARD_COLS = 5;
    private static final int SHARD_ROWS = 3;
    private final float[] shardVx = new float[SHARD_COLS * SHARD_ROWS * 2];
    private final float[] shardVy = new float[SHARD_COLS * SHARD_ROWS * 2];
    private final float[] shardRot = new float[SHARD_COLS * SHARD_ROWS * 2];
    private final float[] shardDelay = new float[SHARD_COLS * SHARD_ROWS * 2];

    private static final int BLOCK_COLS = 8;
    private static final int BLOCK_ROWS = 3;
    private final float[] blockVx = new float[BLOCK_COLS * BLOCK_ROWS];
    private final float[] blockVy = new float[BLOCK_COLS * BLOCK_ROWS];
    private final float[] blockRot = new float[BLOCK_COLS * BLOCK_ROWS];
    private final float[] blockDelay = new float[BLOCK_COLS * BLOCK_ROWS];

    public NexogramDeletePreviewView(Context context, int initialStyle) {
        super(context);
        this.style = initialStyle;
        borderPaint.setStyle(Paint.Style.STROKE);
        borderPaint.setStrokeWidth(AndroidUtilities.dpf2(1f));

        textPaint.setColor(0xFFFFFFFF);
        textPaint.setTextSize(AndroidUtilities.dp(14f));
        textPaint.setTypeface(AndroidUtilities.bold());

        metaPaint.setColor(0xB8FFFFFF);
        metaPaint.setTextSize(AndroidUtilities.dp(11f));
        metaPaint.setTextAlign(Paint.Align.RIGHT);

        peelBackPaint.setColor(0xFF1D4E89);
        shadowPaint.setColor(0x66000000);

        initSeeds();
        applyDesignColors();
        setOnClickListener(v -> replay());
    }

    private void applyDesignColors() {
        NexogramDesign d = NexogramPalette.displayDesign();
        int background = Theme.getColor(Theme.key_windowBackgroundGray);
        int tint = d.wallpaperOverlay();
        background = NexogramDesign.blend(background, tint | 0xff000000, (tint >>> 24) / 255f);
        bgPaint.setColor(background);
        borderPaint.setColor(NexogramDesignUi.alpha(NexogramDesign.foreground(background), 27));
        int bubble = Theme.getColor(Theme.key_chat_outBubble);
        bubbleStart = NexogramDesign.blend(background, bubble | 0xff000000, (bubble >>> 24) / 255f);
        bubbleEnd = NexogramDesign.blend(bubbleStart, background, .05f);
        bubbleFg = NexogramDesign.readable(Theme.getColor(Theme.key_chat_messageTextOut), bubbleStart, 4.5);
        particleMid = NexogramDesign.blend(bubbleStart, 0xFFFFFFFF, 0.36f);
        particleLight = NexogramDesign.blend(bubbleStart, 0xFFFFFFFF, 0.72f);
        bubbleRadDp = d.bubbleRadiusDp(SharedConfig.bubbleRadius);
        peelBackPaint.setColor(NexogramDesign.blend(bubbleStart, 0xFF000000, 0.32f));
        textPaint.setColor(bubbleFg);
        metaPaint.setColor(Color.argb(190, Color.red(bubbleFg), Color.green(bubbleFg), Color.blue(bubbleFg)));
    }

    private void initSeeds() {
        Random rnd = new Random(42L);
        for (int i = 0; i < DUST_COUNT; i++) {
            dustX[i] = rnd.nextFloat();
            dustY[i] = rnd.nextFloat();
            dustVx[i] = 0.25f + rnd.nextFloat() * 0.75f;
            dustVy[i] = -0.15f - rnd.nextFloat() * 0.65f;
            dustSize[i] = 1.6f + rnd.nextFloat() * 2.4f;
            dustDelay[i] = dustX[i] * 0.48f + rnd.nextFloat() * 0.14f;
            dustTone[i] = rnd.nextInt(3);
        }
        for (int i = 0; i < shardVx.length; i++) {
            shardVx[i] = (rnd.nextFloat() - 0.5f) * 2.0f;
            shardVy[i] = -0.35f + rnd.nextFloat() * 1.4f;
            shardRot[i] = (rnd.nextFloat() - 0.5f) * 140f;
            shardDelay[i] = rnd.nextFloat() * 0.22f;
        }
        for (int i = 0; i < blockVx.length; i++) {
            int col = i % BLOCK_COLS;
            float bias = ((float) col / BLOCK_COLS) - 0.5f;
            blockVx[i] = bias * 1.5f + (rnd.nextFloat() - 0.5f) * 0.9f;
            blockVy[i] = -0.45f - rnd.nextFloat() * 0.45f;
            blockRot[i] = (rnd.nextFloat() - 0.5f) * 180f;
            blockDelay[i] = rnd.nextFloat() * 0.26f;
        }
    }

    public void setStyle(int style) {
        this.style = style;
        replay();
    }

    public void setSpeed(int percent) {
        speed = NexogramDeleteMotion.speed(percent);
        replay();
    }

    public int getDurationMs() {
        return NexogramDeleteMotion.duration(style, speed);
    }

    public void replay() {
        if (animator != null) {
            animator.cancel();
        }
        rawProgress = 0f;
        invalidate();
        duration = getDurationMs();
        if (duration == 0 || !isAttachedToWindow() || !NexogramChoiceChip.motionEnabled()) return;
        animator = ValueAnimator.ofFloat(0f, 1f);
        animator.setDuration(NexogramDeleteMotion.loopDuration(duration));
        animator.setRepeatCount(ValueAnimator.INFINITE);
        animator.setInterpolator(new LinearInterpolator());
        animator.addUpdateListener(a -> {
            rawProgress = (float) a.getAnimatedValue();
            invalidate();
        });
        animator.start();
    }

    @Override
    protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        replay();
    }

    @Override
    protected void onDetachedFromWindow() {
        if (animator != null) {
            animator.cancel();
            animator = null;
        }
        if (sample != null) sample.recycle();
        sample = null;
        super.onDetachedFromWindow();
    }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        int w = MeasureSpec.getSize(widthMeasureSpec);
        int h = AndroidUtilities.dp(116f);
        setMeasuredDimension(w, resolveSize(h, heightMeasureSpec));
    }

    @Override
    protected void onDraw(@NonNull Canvas canvas) {
        int w = getWidth();
        int h = getHeight();
        if (w <= 0 || h <= 0) return;

        float cardR = AndroidUtilities.dp(16f);
        cardRect.set(0, 0, w, h);
        canvas.drawRoundRect(cardRect, cardR, cardR, bgPaint);
        canvas.drawRoundRect(cardRect, cardR, cardR, borderPaint);

        float bw = Math.min(w - AndroidUtilities.dp(44f), AndroidUtilities.dp(196f));
        float bh = AndroidUtilities.dp(44f);
        float bx = (w - bw) * 0.5f;
        float by = (h - bh) * 0.5f;
        if (bw < 1 || bh < 1) return;
        if (bubbleRect.left != bx || bubbleRect.top != by || bubbleRect.right != bx + bw || bubbleRect.bottom != by + bh) {
            bubbleRect.set(bx, by, bx + bw, by + bh);
            bubblePaint.setShader(new LinearGradient(bx, by, bx + bw, by + bh,
                    bubbleStart, bubbleEnd, Shader.TileMode.CLAMP));
        }

        float t = NexogramDeleteMotion.previewTime(rawProgress, duration);
        if (NexogramDeleteMotion.supports(style)) {
            if (t >= 1) return;
            if (sample == null || sample.getWidth() != Math.round(bw) || sample.getHeight() != Math.round(bh)) {
                if (sample != null) sample.recycle();
                sample = Bitmap.createBitmap(Math.round(bw), Math.round(bh), Bitmap.Config.ARGB_8888);
                Canvas buffer = new Canvas(sample);
                buffer.translate(-bx, -by);
                drawIntactBubble(buffer, bubbleRect, 1f);
            }
            renderer.draw(canvas, sample, style, t, bx, by, bw, bh, AndroidUtilities.density, false);
            return;
        }
        if (t <= 0.001f) {
            drawIntactBubble(canvas, bubbleRect, 1f);
            return;
        }
        if (t >= 0.999f) {
            return;
        }

        switch (style) {
            case NexogramConfig.DELETE_ANIM_OFF:
                drawIntactBubble(canvas, bubbleRect, Math.max(0f, 1f - t * 2.2f));
                break;
            case NexogramConfig.DELETE_ANIM_THANOS:
                drawThanosPreview(canvas, t);
                break;
            case NexogramConfig.DELETE_ANIM_SHATTER:
                drawShatterPreview(canvas, t);
                break;
            case NexogramConfig.DELETE_ANIM_PEEL:
                drawPeelPreview(canvas, t);
                break;
            case NexogramConfig.DELETE_ANIM_BLOCKS:
                drawBlocksPreview(canvas, t);
                break;
            case NexogramConfig.DELETE_ANIM_SAND:
                drawSandPreview(canvas, t);
                break;
        }
    }

    private void drawIntactBubble(Canvas canvas, RectF r, float alpha) {
        if (alpha <= 0.01f) return;
        float rad = AndroidUtilities.dp(bubbleRadDp);
        int a = Math.round(255 * Math.max(0f, Math.min(1f, alpha)));
        bubblePaint.setAlpha(a);
        canvas.drawRoundRect(r, rad, rad, bubblePaint);
        bubblePaint.setAlpha(255);

        textPaint.setAlpha(a);
        metaPaint.setAlpha(Math.round(.9f * a));
        float padding = AndroidUtilities.dp(14f);
        if (r.width() > padding * 2 + textPaint.measureText("Привет!")) {
            String message = r.width() >= padding * 2 + textPaint.measureText("Привет! Как дела?")
                    ? "Привет! Как дела?" : "Привет!";
            canvas.drawText(message, r.left + padding, r.top + AndroidUtilities.dp(19f), textPaint);
            canvas.drawText("21:54  ✓✓", r.right - padding, r.bottom - AndroidUtilities.dp(8f), metaPaint);
        }
    }

    private void drawThanosPreview(Canvas canvas, float t) {
        float cutX = bubbleRect.left + bubbleRect.width() * Math.min(1f, t * 1.15f);
        canvas.save();
        canvas.clipRect(cutX, bubbleRect.top - 4, bubbleRect.right + 4, bubbleRect.bottom + 4);
        drawIntactBubble(canvas, bubbleRect, 1f);
        canvas.restore();

        float d = AndroidUtilities.density;
        for (int i = 0; i < DUST_COUNT; i++) {
            float local = (t - dustDelay[i]) / 0.55f;
            if (local <= 0f || local >= 1f) continue;
            float sx = bubbleRect.left + dustX[i] * bubbleRect.width();
            float sy = bubbleRect.top + dustY[i] * bubbleRect.height();
            float px = sx + dustVx[i] * local * 46f * d;
            float py = sy + dustVy[i] * local * 28f * d;
            float alpha = 1f - local * local;
            particlePaint.setColor(dustTone[i] == 0 ? bubbleStart : (dustTone[i] == 1 ? particleMid : particleLight));
            particlePaint.setAlpha(Math.round(255 * alpha));
            canvas.drawCircle(px, py, dustSize[i] * d * 0.55f, particlePaint);
        }
    }

    private void drawShatterPreview(Canvas canvas, float t) {
        float d = AndroidUtilities.density;
        float cw = bubbleRect.width() / SHARD_COLS;
        float ch = bubbleRect.height() / SHARD_ROWS;
        int idx = 0;
        for (int row = 0; row < SHARD_ROWS; row++) {
            for (int col = 0; col < SHARD_COLS; col++) {
                float x0 = bubbleRect.left + col * cw;
                float y0 = bubbleRect.top + row * ch;
                float x1 = x0 + cw;
                float y1 = y0 + ch;
                for (int tri = 0; tri < 2; tri++, idx++) {
                    float local = Math.max(0f, (t - shardDelay[idx]) / 0.78f);
                    if (local >= 1f) continue;
                    float alpha = 1f - local * local;
                    float dx = shardVx[idx] * local * 38f * d;
                    float dy = (shardVy[idx] * local + 0.9f * local * local) * 44f * d;
                    float cx = (x0 + x1) * 0.5f;
                    float cy = (y0 + y1) * 0.5f;

                    shardPath.reset();
                    if (tri == 0) {
                        shardPath.moveTo(x0, y0);
                        shardPath.lineTo(x1, y0);
                        shardPath.lineTo(x0, y1);
                    } else {
                        shardPath.moveTo(x1, y0);
                        shardPath.lineTo(x1, y1);
                        shardPath.lineTo(x0, y1);
                    }
                    shardPath.close();

                    canvas.save();
                    canvas.translate(cx + dx, cy + dy);
                    canvas.rotate(shardRot[idx] * local);
                    canvas.translate(-cx, -cy);
                    particlePaint.setColor(tri == 0 ? bubbleStart : bubbleEnd);
                    particlePaint.setAlpha(Math.round(255 * alpha));
                    canvas.drawPath(shardPath, particlePaint);
                    borderPaint.setColor(Color.argb(Math.round(160 * alpha), 255, 255, 255));
                    canvas.drawPath(shardPath, borderPaint);
                    canvas.restore();
                }
            }
        }
    }

    private void drawPeelPreview(Canvas canvas, float t) {
        float foldX = bubbleRect.right - bubbleRect.width() * t * 1.15f;
        canvas.save();
        clipPath.reset();
        clipPath.addRoundRect(bubbleRect, AndroidUtilities.dp(bubbleRadDp), AndroidUtilities.dp(bubbleRadDp), Path.Direction.CW);
        canvas.clipPath(clipPath);
        canvas.clipRect(bubbleRect.left, bubbleRect.top, foldX, bubbleRect.bottom);
        drawIntactBubble(canvas, bubbleRect, 1f);
        canvas.restore();

        // Curled backside of peeled sticker
        float flapW = Math.min(AndroidUtilities.dp(34f), bubbleRect.right - foldX);
        if (flapW > 2f && foldX > bubbleRect.left - AndroidUtilities.dp(20f)) {
            tmpRect.set(foldX - flapW * 0.85f, bubbleRect.top - AndroidUtilities.dp(4f) * t,
                    foldX, bubbleRect.bottom - AndroidUtilities.dp(3f) * t);
            canvas.drawRoundRect(tmpRect, AndroidUtilities.dp(6f), AndroidUtilities.dp(6f), shadowPaint);
            tmpRect.offset(AndroidUtilities.dp(2f), -AndroidUtilities.dp(2f));
            peelBackPaint.setAlpha(Math.round(245 * (1f - t * 0.55f)));
            canvas.drawRoundRect(tmpRect, AndroidUtilities.dp(6f), AndroidUtilities.dp(6f), peelBackPaint);
        }
    }

    private void drawBlocksPreview(Canvas canvas, float t) {
        float d = AndroidUtilities.density;
        float cw = bubbleRect.width() / BLOCK_COLS;
        float ch = bubbleRect.height() / BLOCK_ROWS;
        int idx = 0;
        for (int row = 0; row < BLOCK_ROWS; row++) {
            for (int col = 0; col < BLOCK_COLS; col++, idx++) {
                float local = Math.max(0f, (t - blockDelay[idx]) / 0.74f);
                if (local >= 1f) continue;
                float alpha = 1f - local * local;
                float cx = bubbleRect.left + (col + 0.5f) * cw;
                float cy = bubbleRect.top + (row + 0.5f) * ch;
                float dx = blockVx[idx] * local * 42f * d;
                float dy = (blockVy[idx] * local + 1.25f * local * local) * 48f * d;
                float half = Math.min(cw, ch) * 0.44f * (1f - local * 0.25f);

                canvas.save();
                canvas.translate(cx + dx, cy + dy);
                canvas.rotate(blockRot[idx] * local);
                particlePaint.setColor((row + col) % 2 == 0 ? bubbleStart : bubbleEnd);
                particlePaint.setAlpha(Math.round(255 * alpha));
                tmpRect.set(-half, -half, half, half);
                canvas.drawRoundRect(tmpRect, AndroidUtilities.dp(2f), AndroidUtilities.dp(2f), particlePaint);
                canvas.restore();
            }
        }
    }

    private void drawSandPreview(Canvas canvas, float t) {
        float cutY = bubbleRect.bottom - bubbleRect.height() * Math.min(1f, t * 1.15f);
        canvas.save();
        canvas.clipRect(bubbleRect.left - 2, bubbleRect.top - 2, bubbleRect.right + 2, cutY);
        drawIntactBubble(canvas, bubbleRect, 1f);
        canvas.restore();

        float d = AndroidUtilities.density;
        float floorY = getHeight() - AndroidUtilities.dp(10f);
        for (int i = 0; i < DUST_COUNT; i++) {
            float delay = (1f - dustY[i]) * 0.5f;
            float local = (t - delay) / 0.52f;
            if (local <= 0f || local >= 1f) continue;
            float sx = bubbleRect.left + dustX[i] * bubbleRect.width();
            float sy = bubbleRect.top + dustY[i] * bubbleRect.height();
            float py = Math.min(floorY, sy + (local * local) * 62f * d);
            float px = sx + (dustVx[i] - 0.5f) * local * 18f * d;
            float alpha = 1f - local * local;
            particlePaint.setColor(dustTone[i] == 0 ? bubbleStart : (dustTone[i] == 1 ? particleMid : particleLight));
            particlePaint.setAlpha(Math.round(255 * alpha));
            canvas.drawCircle(px, py, dustSize[i] * d * 0.5f, particlePaint);
        }
    }
}
