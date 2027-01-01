package com.radolyn.ayugram.nexogram;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PathMeasure;
import android.graphics.Shader;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.os.SystemClock;
import android.view.Gravity;
import android.view.View;
import android.view.accessibility.AccessibilityNodeInfo;
import android.widget.LinearLayout;
import android.widget.RadioButton;
import android.widget.TextView;

import androidx.core.graphics.ColorUtils;

import com.radolyn.ayugram.nexogram.NexogramRoundVideoShape.RoundVideoShape;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.MessagesController;
import org.telegram.messenger.R;
import org.telegram.ui.ActionBar.AlertDialog;
import org.telegram.ui.ActionBar.BaseFragment;
import org.telegram.ui.ActionBar.Theme;

import static android.view.ViewGroup.LayoutParams.MATCH_PARENT;
import static android.view.ViewGroup.LayoutParams.WRAP_CONTENT;
import static org.telegram.messenger.AndroidUtilities.dp;
import static org.telegram.messenger.LocaleController.getString;

/** Camera-free, self-contained preview. The draft belongs to this dialog only. */
public final class NexogramRoundVideoShapeUi {
    private NexogramRoundVideoShapeUi() {}

    private static String label(RoundVideoShape shape) {
        switch (shape) {
            case HEART: return getString(R.string.NexogramRoundHeart);
            case HEXAGON: return getString(R.string.NexogramRoundHexagon);
            case SQUIRCLE: return getString(R.string.NexogramRoundSquircle);
            default: return getString(R.string.NexogramRoundCircle);
        }
    }

    private static RoundVideoShape selected() {
        return NexogramRoundVideoShape.read(MessagesController.getGlobalMainSettings());
    }

    public static String currentLabel() {
        return label(selected());
    }

    public static void show(BaseFragment parent, Runnable onApplied) {
        final Context context = parent.getParentActivity();
        if (context == null || parent.isFinished) return;

        final int bg = parent.getThemedColor(Theme.key_dialogBackground);
        final int text = parent.getThemedColor(Theme.key_dialogTextBlack);
        final int ink = contrasting(parent.getThemedColor(Theme.key_dialogButton), bg, text, 3.1);
        final int secondary = contrasting(parent.getThemedColor(Theme.key_dialogTextGray3), bg, text, 4.5);
        final LinearLayout root = new LinearLayout(context);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(20), 0, dp(20), dp(6));

        final Preview preview = new Preview(context, selected(), ink);
        root.addView(preview, MATCH_PARENT, dp(156));
        final TextView name = new TextView(context);
        name.setGravity(Gravity.CENTER);
        name.setTextColor(text);
        name.setTextSize(17);
        name.setTypeface(AndroidUtilities.bold());
        name.setText(label(preview.shape));
        name.setPadding(0, dp(4), 0, dp(12));
        name.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        root.addView(name, MATCH_PARENT, WRAP_CONTENT);

        final LinearLayout controls = new LinearLayout(context);
        controls.setOrientation(LinearLayout.HORIZONTAL);
        controls.setPadding(dp(3), dp(3), dp(3), dp(3));
        controls.setBaselineAligned(false);
        final GradientDrawable backdrop = new GradientDrawable();
        backdrop.setColor(ColorUtils.blendARGB(bg, text, .06f));
        backdrop.setCornerRadius(dp(18));
        controls.setBackground(backdrop);
        root.addView(controls, MATCH_PARENT, WRAP_CONTENT);
        for (RoundVideoShape shape : RoundVideoShape.values()) {
            final ShapeButton button = new ShapeButton(context, shape, ink, text);
            controls.addView(button, new LinearLayout.LayoutParams(0, dp(50), 1f));
            button.setSelected(shape == preview.shape);
            button.setOnClickListener(v -> {
                if (shape == preview.shape) return;
                preview.change(shape);
                name.setText(label(shape));
                for (int i = 0; i < controls.getChildCount(); i++) {
                    controls.getChildAt(i).setSelected(controls.getChildAt(i) == v);
                }
            });
        }
        final TextView hint = new TextView(context);
        hint.setText(getString(R.string.NexogramRoundHint));
        hint.setGravity(Gravity.CENTER);
        hint.setTextColor(secondary);
        hint.setTextSize(14);
        hint.setPadding(0, dp(14), 0, dp(4));
        root.addView(hint, MATCH_PARENT, WRAP_CONTENT);

        parent.showDialog(new AlertDialog.Builder(context, parent.getResourceProvider())
                .setTitle(getString(R.string.NexogramRoundTitle))
                .setView(root)
                .setNegativeButton(getString(R.string.Cancel), null)
                .setPositiveButton(getString(R.string.Apply), (dialog, which) -> {
                    NexogramRoundVideoShape.save(MessagesController.getGlobalMainSettings(), preview.shape.id);
                    if (onApplied != null) onApplied.run();
                }).create());
    }

    private static int contrasting(int color, int bg, int text, double ratio) {
        bg = ColorUtils.setAlphaComponent(bg, 255);
        color = ColorUtils.compositeColors(color, bg);
        if (ColorUtils.calculateContrast(color, bg) >= ratio) return color;
        if (ColorUtils.calculateContrast(text, bg) >= ratio) return ColorUtils.compositeColors(text, bg);
        return ColorUtils.calculateContrast(Color.WHITE, bg) >= ratio ? Color.WHITE : Color.BLACK;
    }

    private static final class ShapeButton extends View {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path icon = new Path();
        private final RoundVideoShape shape;
        private final int ink, normal, onInk;

        ShapeButton(Context context, RoundVideoShape shape, int ink, int normal) {
            super(context);
            this.shape = shape;
            this.ink = ink;
            this.normal = normal;
            onInk = ColorUtils.calculateContrast(Color.WHITE, ink) >= 4.5 ? Color.WHITE : Color.BLACK;
            setContentDescription(label(shape));
            setFocusable(true);
            setBackground(Theme.createSelectorDrawable(ColorUtils.setAlphaComponent(normal, 24), 2));
            paint.setStrokeWidth(AndroidUtilities.dpf2(1.8f));
        }

        @Override protected void onSizeChanged(int w, int h, int oldw, int oldh) {
            float radius = Math.min(dp(13), Math.min(w, h) * .28f);
            NexogramRoundVideoShape.buildPath(icon, shape, w * .5f, h * .5f, radius);
        }

        @Override public void setSelected(boolean selected) {
            super.setSelected(selected);
            invalidate();
        }

        @Override public void onInitializeAccessibilityNodeInfo(AccessibilityNodeInfo info) {
            super.onInitializeAccessibilityNodeInfo(info);
            info.setClassName(RadioButton.class.getName());
            info.setCheckable(true);
            if (Build.VERSION.SDK_INT >= 36) {
                info.setChecked(isSelected() ? AccessibilityNodeInfo.CHECKED_STATE_TRUE
                        : AccessibilityNodeInfo.CHECKED_STATE_FALSE);
            } else {
                setLegacyChecked(info, isSelected());
            }
        }

        @SuppressWarnings("deprecation") // Android 6–15 only expose the boolean overload.
        private static void setLegacyChecked(AccessibilityNodeInfo info, boolean checked) {
            info.setChecked(checked);
        }

        @Override protected void onDraw(Canvas canvas) {
            if (isSelected()) {
                paint.setColor(ink);
                paint.setStyle(Paint.Style.FILL);
                canvas.drawRoundRect(dp(1), dp(1), getWidth() - dp(1), getHeight() - dp(1), dp(15), dp(15), paint);
            }
            paint.setStyle(isSelected() ? Paint.Style.FILL : Paint.Style.STROKE);
            paint.setColor(isSelected() ? onInk : normal);
            canvas.drawPath(icon, paint);
        }
    }

    /** The same 512 rays as the encoder. Reuse the mask and track until size or shape changes. */
    private static final class Preview extends View {
        private static final int MORPH_MS = 280;
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path mask = new Path(), progress = new Path();
        private final PathMeasure measure = new PathMeasure();
        private final float[] displayed, from;
        private final int ink, sky, ridge, near;
        private final long created = SystemClock.uptimeMillis();
        private LinearGradient gradient;
        private RoundVideoShape shape;
        private long transitionStart = -1;
        private boolean dirty = true;

        Preview(Context context, RoundVideoShape shape, int ink) {
            super(context);
            this.shape = shape;
            this.ink = ink;
            displayed = NexogramRoundVideoShape.radii(shape);
            from = displayed.clone();
            sky = ColorUtils.blendARGB(ink, Color.WHITE, .62f);
            ridge = ColorUtils.blendARGB(ink, Color.BLACK, .21f);
            near = ColorUtils.blendARGB(ink, Color.BLACK, .47f);
            paint.setStrokeCap(Paint.Cap.ROUND);
            setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        }

        void change(RoundVideoShape next) {
            System.arraycopy(displayed, 0, from, 0, from.length);
            shape = next;
            transitionStart = SystemClock.uptimeMillis();
            invalidate();
        }

        @Override protected void onSizeChanged(int w, int h, int oldw, int oldh) {
            gradient = new LinearGradient(0, 0, 0, Math.max(h, 1), ink, sky, Shader.TileMode.CLAMP);
            dirty = true;
        }

        @Override protected void onDraw(Canvas canvas) {
            final long now = SystemClock.uptimeMillis();
            final boolean animate = Build.VERSION.SDK_INT < 26 || ValueAnimator.areAnimatorsEnabled();
            final float x = getWidth() * .5f, y = getHeight() * .5f;
            final float r = Math.min(x, y) - dp(5);
            if (r <= 0f) return;
            if (transitionStart >= 0) {
                float t = animate ? Math.min(1f, (now - transitionStart) / (float) MORPH_MS) : 1f;
                NexogramRoundVideoShape.interpolate(from, shape, t * t * (3f - 2f * t), displayed);
                if (t >= 1f) transitionStart = -1;
                dirty = true;
            }
            if (dirty) {
                NexogramRoundVideoShape.outline(mask, displayed, x, y, r);
                measure.setPath(mask, true);
                dirty = false;
            }
            final float phase = animate ? (now - created) % 6000L / 6000f : .65f;
            final float drift = (float) Math.sin(phase * 2 * Math.PI);
            paint.setStyle(Paint.Style.FILL);
            paint.setShader(gradient);
            canvas.drawPath(mask, paint);
            paint.setShader(null);
            int save = canvas.save();
            canvas.clipPath(mask);
            paint.setColor(0xfffcf4da);
            canvas.drawCircle(x + r * (.22f + .06f * drift), y - r * .26f, r * .17f, paint);
            paint.setColor(ridge);
            canvas.drawCircle(x - r * (.62f + .05f * drift), y + r * .97f, r, paint);
            paint.setColor(near);
            canvas.drawCircle(x + r * (.55f + .09f * drift), y + r * 1.26f, r * 1.16f, paint);
            canvas.restoreToCount(save);

            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(dp(2));
            paint.setColor(ColorUtils.setAlphaComponent(ink, 128));
            canvas.drawPath(mask, paint);
            progress.rewind();
            measure.getSegment(0, measure.getLength() * phase, progress, true);
            paint.setColor(0xe6ffffff);
            canvas.drawPath(progress, paint);
            if (animate && isShown() && getWindowVisibility() == VISIBLE) {
                if (transitionStart >= 0) postInvalidateOnAnimation();
                else postInvalidateDelayed(33L);
            }
        }
    }
}
