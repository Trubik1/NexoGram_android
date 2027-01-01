package com.radolyn.ayugram.nexogram;

import static org.telegram.messenger.AndroidUtilities.dp;

import android.content.Context;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import org.telegram.ui.ActionBar.Theme;

final class NexogramUpdateUi {
    private NexogramUpdateUi() {}

    static void style(boolean dark, TextView section, TextView body, TextView status,
                      TextView size, TextView secondary, TextView primary) {
        NexogramUpdateStyle s = new NexogramUpdateStyle(NexogramConfig.getDesign(), dark);
        section.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        section.setTextColor(s.secondary);
        section.setLetterSpacing(.035f);
        body.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
        body.setTextColor(s.text);
        boolean hasNotes = body.length() > 0;
        section.setVisibility(hasNotes ? View.VISIBLE : View.GONE);
        body.setVisibility(hasNotes ? View.VISIBLE : View.GONE);
        status.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        status.setTextColor(s.secondary);
        size.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        size.setTextColor(s.text);
        size.setBackground(Theme.createRoundRectDrawable(dp(12), Theme.multAlpha(s.text, .085f)));
        button(primary, s.button, s.onButton);
        button(secondary, Theme.multAlpha(s.text, .09f), s.text);
    }

    private static void button(TextView button, int color, int text) {
        button.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
        button.setTextColor(text);
        button.setPadding(dp(12), dp(10), dp(12), dp(10));
        button.setMinHeight(dp(48));
        button.setBackground(Theme.createSimpleSelectorRoundRectDrawable(
                dp(20), color, NexogramDesign.blend(color, text, .14f)));
    }

    /** Re-evaluate the current labels after every update state change, including split-screen resize. */
    static final class Actions extends LinearLayout {
        Actions(Context context) {
            super(context);
            setGravity(Gravity.CENTER_VERTICAL);
        }

        @Override protected void onMeasure(int widthSpec, int heightSpec) {
            if (getChildCount() == 3 && MeasureSpec.getMode(widthSpec) != MeasureSpec.UNSPECIFIED) {
                TextView first = (TextView) getChildAt(0);
                TextView last = (TextView) getChildAt(2);
                int max = (int) Math.ceil(Math.max(first.getPaint().measureText(first.getText().toString()),
                        last.getPaint().measureText(last.getText().toString())));
                boolean stacked = NexogramUpdateStyle.stack(MeasureSpec.getSize(widthSpec)
                        - getPaddingLeft() - getPaddingRight(), max, dp(12), dp(8));
                setOrientation(stacked ? VERTICAL : HORIZONTAL);
                for (int i = 0; i < 3; i++) {
                    LayoutParams lp = (LayoutParams) getChildAt(i).getLayoutParams();
                    if (i == 1) {
                        lp.width = stacked ? 1 : dp(8);
                        lp.height = stacked ? dp(8) : 1;
                    } else {
                        lp.width = stacked ? LayoutParams.MATCH_PARENT : 0;
                        lp.height = LayoutParams.WRAP_CONTENT;
                        lp.weight = stacked ? 0f : 1f;
                    }
                }
            }
            super.onMeasure(widthSpec, heightSpec);
        }
    }

    /** Only the content contributes to height. Both visual layers exactly cover the resulting viewport. */
    static FrameLayout card(Context context, LinearLayout content, View backdrop, View tint) {
        ScrollView viewport = new ScrollView(context);
        viewport.setFillViewport(false);
        viewport.setOverScrollMode(View.OVER_SCROLL_IF_CONTENT_SCROLLS);
        viewport.addView(content, ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        FrameLayout card = new FrameLayout(context) {
            @Override protected void onMeasure(int widthSpec, int heightSpec) {
                int width = MeasureSpec.getMode(widthSpec) == MeasureSpec.UNSPECIFIED
                        ? dp(460) : Math.min(dp(460), MeasureSpec.getSize(widthSpec));
                int height = MeasureSpec.getMode(heightSpec) == MeasureSpec.UNSPECIFIED
                        ? getResources().getDisplayMetrics().heightPixels - dp(48) : MeasureSpec.getSize(heightSpec);
                int w = MeasureSpec.makeMeasureSpec(width, MeasureSpec.EXACTLY);
                viewport.measure(w, MeasureSpec.makeMeasureSpec(Math.max(0, height), MeasureSpec.AT_MOST));
                int actual = NexogramUpdateStyle.height(viewport.getMeasuredHeight(), height);
                int h = MeasureSpec.makeMeasureSpec(actual, MeasureSpec.EXACTLY);
                backdrop.measure(w, h);
                tint.measure(w, h);
                setMeasuredDimension(width, actual);
            }
        };
        card.addView(backdrop, ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT);
        card.addView(tint, ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT);
        card.addView(viewport, ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        return card;
    }
}
