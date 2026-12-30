package com.radolyn.ayugram.nexogram;

import static org.telegram.messenger.AndroidUtilities.dp;

import android.content.Context;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffColorFilter;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.ImageView;

import com.radolyn.ayugram.nexogram.NexogramDesign.Shape;

import org.telegram.messenger.R;
import org.telegram.ui.Components.RLottieDrawable;
import org.telegram.ui.Components.RLottieImageView;

/**
 * Reusable helpers for Nexogram's bundled Material 3 Expressive Lottie vectors
 * (all single-layer white 512x512 compositions tinted cleanly to any accent color).
 */
public final class NexogramExpressive {

    private NexogramExpressive() {}

    public static int shapeRawRes(Shape shape) {
        if (shape == null) return 0;
        switch (shape) {
            case COOKIE_4: return R.raw.nexogram_me_shape_cookie4;
            case COOKIE_6: return R.raw.nexogram_me_shape_cookie6;
            case CLOVER_8: return R.raw.nexogram_me_shape_clover8;
            case FLOWER: return R.raw.nexogram_me_shape_flower;
            case GEM: return R.raw.nexogram_me_shape_gem;
            case SOFTBURST: return R.raw.nexogram_me_shape_softburst;
            case ARCH: return R.raw.nexogram_me_shape_arch;
            case PILL: return R.raw.nexogram_me_shape_pill;
            default: return 0;
        }
    }

    /** Creates an RLottieImageView playing a Material Expressive animation tinted to tintColor. */
    public static RLottieImageView lottieIcon(Context context, int rawRes, int sizeDp, int tintColor, boolean autoRepeat) {
        RLottieImageView view = new RLottieImageView(context);
        int sizePx = Math.max(16, dp(sizeDp));
        view.setAutoRepeat(autoRepeat);
        view.setAnimation(rawRes, sizePx, sizePx);
        view.setScaleType(ImageView.ScaleType.FIT_CENTER);
        applyTint(view, tintColor);
        if (NexogramChoiceChip.motionEnabled()) {
            view.playAnimation();
        }
        return view;
    }

    /** Updates tint on both the ImageView and underlying RLottieDrawable safely. */
    public static void applyTint(RLottieImageView view, int tintColor) {
        if (view == null) return;
        PorterDuffColorFilter filter = new PorterDuffColorFilter(tintColor, PorterDuff.Mode.SRC_IN);
        view.setColorFilter(filter);
        RLottieDrawable drawable = view.getAnimatedDrawable();
        if (drawable != null) {
            drawable.setColorFilter(filter);
        }
    }

    /** Static tinted silhouette View for the chosen Material 3 Expressive shape. */
    public static View shapeView(Context context, Shape shape, int sizeDp, int tintColor) {
        int rawRes = shapeRawRes(shape);
        if (rawRes == 0) {
            View circle = new View(context);
            GradientDrawable bg = new GradientDrawable();
            bg.setShape(GradientDrawable.OVAL);
            bg.setColor(tintColor);
            circle.setBackground(bg);
            return circle;
        }
        RLottieImageView view = new RLottieImageView(context);
        int sizePx = Math.max(16, dp(sizeDp));
        view.setAutoRepeat(false);
        view.setAnimation(rawRes, sizePx, sizePx);
        view.setScaleType(ImageView.ScaleType.FIT_CENTER);
        view.setProgress(0f);
        view.stopAnimation();
        applyTint(view, tintColor);
        return view;
    }

    /** Places a foreground vector icon centered inside the user's chosen M3 Expressive shape badge. */
    public static FrameLayout shapeBadge(Context context, Shape shape, int containerSizeDp, int bgColor, int iconRes, int iconColor) {
        FrameLayout frame = new FrameLayout(context);
        View silhouette = shapeView(context, shape, containerSizeDp, bgColor);
        frame.addView(silhouette, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT, Gravity.CENTER));
        if (iconRes != 0) {
            ImageView icon = new ImageView(context);
            icon.setImageResource(iconRes);
            icon.setColorFilter(iconColor, PorterDuff.Mode.SRC_IN);
            icon.setScaleType(ImageView.ScaleType.FIT_CENTER);
            int iconPx = dp(Math.max(12, Math.round(containerSizeDp * 0.48f)));
            frame.addView(icon, new FrameLayout.LayoutParams(iconPx, iconPx, Gravity.CENTER));
        }
        return frame;
    }

    /** Places a looping Material Expressive Lottie icon centered inside the user's chosen shape badge. */
    public static FrameLayout animatedBadge(Context context, Shape shape, int containerSizeDp, int bgColor, int lottieRes, int lottieSizeDp, int iconColor) {
        FrameLayout frame = new FrameLayout(context);
        View silhouette = shapeView(context, shape, containerSizeDp, bgColor);
        frame.addView(silhouette, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT, Gravity.CENTER));
        RLottieImageView anim = lottieIcon(context, lottieRes, lottieSizeDp, iconColor, true);
        int animPx = dp(lottieSizeDp);
        frame.addView(anim, new FrameLayout.LayoutParams(animPx, animPx, Gravity.CENTER));
        return frame;
    }
}
