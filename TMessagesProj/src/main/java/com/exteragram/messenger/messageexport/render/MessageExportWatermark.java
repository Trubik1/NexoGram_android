package com.exteragram.messenger.messageexport.render;

import static org.telegram.messenger.AndroidUtilities.dp;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.text.TextPaint;

import com.exteragram.messenger.ExteraConfig;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.ui.ActionBar.Theme;

public final class MessageExportWatermark {

    private static final int TOP_GAP = 8;
    private static final int BOTTOM_GAP = 12;
    private static final int PILL_HEIGHT = 26;
    private static final int PILL_PADDING = 9;
    private static final int ICON_SIZE_DP = 13;
    private static final int ICON_GAP_DP = 5;
    private static final int CONTENT_PADDING = 8;
    private static final String BRAND = "Nexogram";

    private final RectF pill = new RectF();
    private final TextPaint textPaint = new TextPaint(Paint.ANTI_ALIAS_FLAG);
    private final Paint iconStrokePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint iconAccentPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path iconOutlinePath = new Path();
    private final Path iconBoltPath = new Path();

    public MessageExportWatermark(Context context) {
        textPaint.setTextSize(dp(12));
        textPaint.setTypeface(AndroidUtilities.bold());

        iconStrokePaint.setStyle(Paint.Style.STROKE);
        iconStrokePaint.setStrokeCap(Paint.Cap.ROUND);
        iconStrokePaint.setStrokeJoin(Paint.Join.ROUND);
        iconStrokePaint.setStrokeWidth(dp(1.6f));

        iconAccentPaint.setStyle(Paint.Style.STROKE);
        iconAccentPaint.setStrokeCap(Paint.Cap.ROUND);
        iconAccentPaint.setStrokeJoin(Paint.Join.ROUND);
        iconAccentPaint.setStrokeWidth(dp(1.7f));
        iconAccentPaint.setColor(0xFF38BDF8);
    }

    public static boolean isEnabled() {
        return ExteraConfig.getMessageExportWatermark();
    }

    public static int getBottomInset() {
        return dp(isEnabled() ? TOP_GAP + PILL_HEIGHT + BOTTOM_GAP : CONTENT_PADDING);
    }

    public void draw(Canvas canvas, int width, float contentBottom, Theme.ResourcesProvider provider) {
        if (!isEnabled()) {
            pill.setEmpty();
            return;
        }
        float left = (width - getPillWidth()) / 2f;
        float top = Math.round(contentBottom) + dp(TOP_GAP);
        if (provider != null && provider.hasGradientService()) {
            canvas.save();
            canvas.translate(left, top);
            provider.applyServiceShaderMatrix(width, 0, left, top);
            drawPill(canvas, 0, 0, provider);
            canvas.restore();
            pill.offset(left, top);
        } else {
            drawPill(canvas, left, top, provider);
        }
    }

    public void drawPill(Canvas canvas, float left, float top, Theme.ResourcesProvider provider) {
        int color = Theme.getColor(Theme.key_chat_serviceText, provider);
        textPaint.setColor(color);
        iconStrokePaint.setColor(color);

        int pillHeight = getPillHeight();
        pill.set(left, top, left + getPillWidth(), top + pillHeight);
        canvas.drawRoundRect(pill, pillHeight / 2f, pillHeight / 2f, Theme.getThemePaint(Theme.key_paint_chatActionBackground, provider));

        float ix = pill.left + dp(PILL_PADDING);
        float iy = pill.centerY() - dp(ICON_SIZE_DP) / 2f;
        float sz = dp(ICON_SIZE_DP);

        iconOutlinePath.reset();
        iconOutlinePath.moveTo(ix + sz * 0.08f, iy + sz * 0.52f);
        iconOutlinePath.lineTo(ix + sz * 0.92f, iy + sz * 0.12f);
        iconOutlinePath.lineTo(ix + sz * 0.54f, iy + sz * 0.92f);
        iconOutlinePath.lineTo(ix + sz * 0.38f, iy + sz * 0.62f);
        iconOutlinePath.close();
        canvas.drawPath(iconOutlinePath, iconStrokePaint);

        iconBoltPath.reset();
        iconBoltPath.moveTo(ix + sz * 0.24f, iy + sz * 0.84f);
        iconBoltPath.lineTo(ix + sz * 0.44f, iy + sz * 0.46f);
        iconBoltPath.lineTo(ix + sz * 0.58f, iy + sz * 0.62f);
        iconBoltPath.lineTo(ix + sz * 0.82f, iy + sz * 0.22f);
        canvas.drawPath(iconBoltPath, iconAccentPaint);

        float tx = ix + sz + dp(ICON_GAP_DP);
        Paint.FontMetrics fm = textPaint.getFontMetrics();
        float ty = pill.centerY() - (fm.ascent + fm.descent) / 2f;
        canvas.drawText(BRAND, tx, ty, textPaint);
    }

    public RectF getBounds() {
        return pill;
    }

    public int getPillWidth() {
        return dp(PILL_PADDING) * 2 + dp(ICON_SIZE_DP) + dp(ICON_GAP_DP) + Math.round(textPaint.measureText(BRAND));
    }

    public int getPillHeight() {
        return dp(PILL_HEIGHT);
    }
}
