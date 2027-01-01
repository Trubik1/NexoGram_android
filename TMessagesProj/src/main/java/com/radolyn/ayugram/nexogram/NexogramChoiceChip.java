package com.radolyn.ayugram.nexogram;

import static org.telegram.messenger.AndroidUtilities.dp;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.PorterDuff;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.os.Build;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.accessibility.AccessibilityNodeInfo;
import android.view.animation.DecelerateInterpolator;
import android.widget.TextView;

import org.telegram.ui.ActionBar.Theme;

/** The same control is used for design sections, presets and media filters. */
public final class NexogramChoiceChip extends TextView {
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Drawable glyph;
    private final boolean swatch;
    private int accent, background, normal, dot;
    private float progress;
    private ValueAnimator animator;

    public NexogramChoiceChip(Context context, CharSequence label, int icon, boolean swatch) {
        super(context);
        this.swatch = swatch;
        setText(label);
        setSingleLine();
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        setGravity(Gravity.CENTER);
        setMinHeight(dp(44));
        setMinWidth(dp(48));
        setPaddingRelative(dp(swatch ? 38 : 14), dp(6), dp(14), dp(6));
        glyph = icon == 0 ? null : context.getResources().getDrawable(icon, context.getTheme()).mutate();
        if (glyph != null) {
            glyph.setBounds(0, 0, dp(18), dp(18));
            setCompoundDrawablePadding(dp(6));
            setCompoundDrawablesRelative(glyph, null, null, null);
        }
        setClickable(true);
        setFocusable(true);
        setBackground(Theme.createRadSelectorDrawable(Theme.getColor(Theme.key_listSelector), 22, 22));
        colors(Theme.getColor(Theme.key_windowBackgroundWhiteBlueText), NexogramDesignUi.surface(), NexogramDesignUi.text());
    }

    public void colors(int value, int surface, int text) {
        dot = value;
        background = surface;
        normal = NexogramDesign.readable(text, surface, 4.5);
        accent = NexogramDesign.readable(value, surface, 3.0);
        update(progress);
    }

    public static boolean motionEnabled() {
        return Build.VERSION.SDK_INT < 26 || ValueAnimator.areAnimatorsEnabled();
    }

    public void checked(boolean active, boolean animate) {
        float target = active ? 1f : 0f;
        if (isSelected() == active && (progress == target || (animate && animator != null))) return;
        setSelected(active);
        if (animator != null) {
            animator.cancel();
            animator = null;
        }
        if (!animate || !isLaidOut() || !motionEnabled()) {
            update(target);
            return;
        }
        animator = ValueAnimator.ofFloat(progress, target);
        animator.setDuration(190);
        animator.setInterpolator(new DecelerateInterpolator(1.6f));
        animator.addUpdateListener(a -> update((float) a.getAnimatedValue()));
        animator.addListener(new AnimatorListenerAdapter() {
            @Override public void onAnimationEnd(Animator animation) {
                if (animator == animation) animator = null;
            }
        });
        animator.start();
    }

    private void update(float progress) {
        this.progress = progress;
        int fill = NexogramDesign.blend(background, accent, .15f);
        int selected = NexogramDesign.readable(accent, fill, 4.5);
        int foreground = NexogramDesign.blend(normal, selected, progress);
        if (getCurrentTextColor() != foreground) setTextColor(foreground);
        if (glyph != null) glyph.setColorFilter(foreground, PorterDuff.Mode.SRC_IN);
        invalidate();
    }

    @Override protected void onDraw(Canvas canvas) {
        int w = getWidth(), h = getHeight();
        float radius = dp(20) - progress * dp(6);
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(NexogramDesign.blend(NexogramDesignUi.alpha(normal, 13),
                NexogramDesignUi.alpha(accent, 38), progress));
        canvas.drawRoundRect(0, dp(3), w, h - dp(3), radius, radius, paint);
        if (progress > 0) {
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(dp(1));
            paint.setColor(NexogramDesignUi.alpha(accent, (int) (progress * 140)));
            canvas.drawRoundRect(dp(1), dp(3), w - dp(1), h - dp(3), radius, radius, paint);
        }
        if (swatch) {
            float x = getLayoutDirection() == LAYOUT_DIRECTION_RTL ? w - dp(20) : dp(20);
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(dot);
            canvas.drawCircle(x, h / 2f, dp(9), paint);
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(dp(1));
            paint.setColor(NexogramDesignUi.alpha(normal, 60));
            canvas.drawCircle(x, h / 2f, dp(9), paint);
            if (progress > 0) {
                paint.setStrokeWidth(dp(2));
                paint.setStrokeCap(Paint.Cap.ROUND);
                paint.setColor(NexogramDesignUi.alpha(NexogramDesign.foreground(dot), (int) (255 * progress)));
                canvas.drawLine(x - dp(4), h / 2f, x - dp(1), h / 2f + dp(3), paint);
                canvas.drawLine(x - dp(1), h / 2f + dp(3), x + dp(4), h / 2f - dp(3), paint);
            }
        }
        super.onDraw(canvas);
    }

    @Override public void onInitializeAccessibilityNodeInfo(AccessibilityNodeInfo info) {
        super.onInitializeAccessibilityNodeInfo(info);
        info.setClassName("android.widget.RadioButton");
        info.setCheckable(true);
        info.setChecked(isSelected());
    }

    @Override protected void onDetachedFromWindow() {
        if (animator != null) {
            animator.cancel();
            animator = null;
            update(isSelected() ? 1f : 0f);
        }
        super.onDetachedFromWindow();
    }
}
