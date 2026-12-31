package com.radolyn.ayugram.nexogram;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import org.telegram.messenger.R;
import org.telegram.messenger.Utilities;

import static com.radolyn.ayugram.nexogram.NexogramDesign.*;
import static org.telegram.messenger.AndroidUtilities.dp;
import static org.telegram.messenger.LocaleController.formatString;

/** Pinned colors, recent choices, then colors in the draft. No per-frame work while scrolling. */
final class NexogramSwatchStrip extends HorizontalScrollView {
    private final LinearLayout row;
    private final NexogramDesign design;
    private final Utilities.Callback<Integer> select;
    private final int surface;
    private NexogramSwatches swatches;

    NexogramSwatchStrip(Context context, NexogramDesign design, int surface, Utilities.Callback<Integer> select) {
        super(context);
        this.surface = surface;
        this.design = design;
        this.select = select;
        setHorizontalScrollBarEnabled(false);
        row = new LinearLayout(context);
        addView(row, -2, -2);
        reload();
    }

    boolean pinned(int color) {
        return swatches.isPinned(color);
    }

    void reload() {
        swatches = NexogramConfig.getSwatches();
        row.removeAllViews();
        for (int color : swatches.visible(design)) {
            boolean pinned = swatches.isPinned(color);
            Dot item = new Dot(getContext(), color, surface);
            item.setContentDescription(formatString(pinned ? R.string.NexogramStudioPinnedColor
                    : R.string.NexogramStudioSetColor, hex(color)));
            if (pinned) {
                item.setImageResource(R.drawable.msg_fave);
                item.setColorFilter(foreground(color));
                item.setPadding(dp(13), dp(13), dp(13), dp(13));
            }
            item.setOnClickListener(v -> select.run(color));
            row.addView(item, dp(48), dp(48));
        }
        post(() -> scrollTo(getLayoutDirection() == LAYOUT_DIRECTION_RTL ? row.getWidth() : 0, 0));
    }

    void highlight(int color) {
        for (int i = 0; i < row.getChildCount(); i++) {
            Dot dot = (Dot) row.getChildAt(i);
            boolean selected = dot.color == color;
            if (selected != dot.isSelected()) {
                dot.setSelected(selected);
                dot.invalidate();
            }
        }
    }

    private static final class Dot extends ImageView {
        final int color, stroke, outline;
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);

        Dot(Context context, int color, int surface) {
            super(context);
            this.color = color;
            stroke = readable(color, surface, 3.0);
            outline = NexogramDesignUi.alpha(foreground(surface), 54);
            setFocusable(true);
        }

        @Override protected void onDraw(Canvas canvas) {
            float x = getWidth() * .5f, y = getHeight() * .5f;
            p.setStyle(Paint.Style.FILL);
            p.setColor(color);
            canvas.drawCircle(x, y, dp(16), p);
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(dp(1));
            p.setColor(outline);
            canvas.drawCircle(x, y, dp(16), p);
            if (isSelected() || isPressed() || isFocused()) {
                p.setStrokeWidth(dp(2));
                p.setColor(stroke);
                canvas.drawCircle(x, y, dp(20), p);
            }
            super.onDraw(canvas);
        }
    }
}
