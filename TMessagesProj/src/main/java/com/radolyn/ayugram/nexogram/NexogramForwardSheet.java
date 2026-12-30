package com.radolyn.ayugram.nexogram;

import android.content.Context;
import android.graphics.PorterDuff;
import android.view.Gravity;
import android.view.View;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.R;
import org.telegram.ui.ActionBar.BaseFragment;
import org.telegram.ui.ActionBar.BottomSheet;
import org.telegram.ui.ActionBar.Theme;

import java.util.function.Consumer;

import static android.view.ViewGroup.LayoutParams.MATCH_PARENT;
import static android.view.ViewGroup.LayoutParams.WRAP_CONTENT;
import static org.telegram.messenger.AndroidUtilities.dp;
import static org.telegram.messenger.LocaleController.getString;

/** A one-shot choice. Dismissing the sheet cancels the action and does not change settings. */
public final class NexogramForwardSheet extends BottomSheet {
    private final BaseFragment parent;
    private final Consumer<Boolean> select;
    private Boolean choice;

    public static void choose(BaseFragment parent, Consumer<Boolean> select) {
        if (parent.getParentActivity() == null) return;
        parent.showDialog(new NexogramForwardSheet(parent, select));
    }

    private NexogramForwardSheet(BaseFragment parent, Consumer<Boolean> select) {
        super(parent.getParentActivity(), false, parent.getResourceProvider());
        this.parent = parent;
        this.select = select;
        Context context = getContext();
        setTitle(getString(R.string.NexogramForwardTitle), true);
        boolean preferred = NexogramConfig.isHideAuthorOnForward();
        LinearLayout content = new LinearLayout(context);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPaddingRelative(dp(12), 0, dp(12), dp(10));
        content.addView(option(false, !preferred), MATCH_PARENT, WRAP_CONTENT);
        content.addView(option(true, preferred), MATCH_PARENT, WRAP_CONTENT);
        TextView hint = NexogramDesignUi.label(context, getString(R.string.NexogramForwardOneTime),
                14, NexogramDesignUi.secondary(), false);
        hint.setPaddingRelative(dp(10), dp(12), dp(10), dp(4));
        content.addView(hint, MATCH_PARENT, WRAP_CONTENT);
        ScrollView scroll = new ScrollView(context);
        scroll.addView(content, MATCH_PARENT, WRAP_CONTENT);
        setCustomView(scroll);
    }

    private View option(boolean hide, boolean preferred) {
        Context context = getContext();
        int background = Theme.getColor(Theme.key_dialogBackground);
        int accent = NexogramDesign.readable(Theme.getColor(Theme.key_windowBackgroundWhiteBlueText), background, 4.5);
        int foreground = NexogramDesign.readable(NexogramDesignUi.text(), background, 4.5);
        int muted = NexogramDesign.readable(NexogramDesignUi.secondary(), background, 4.5);
        LinearLayout row = new LinearLayout(context);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPaddingRelative(dp(10), dp(10), dp(10), dp(10));
        row.setMinimumHeight(dp(68));
        row.setFocusable(true);
        row.setBackground(Theme.createRadSelectorDrawable(Theme.getColor(Theme.key_listSelector), 18, 18));
        ImageView icon = new ImageView(context);
        icon.setImageResource(hide ? R.drawable.msg_secret : R.drawable.msg_forward);
        icon.setColorFilter(preferred ? accent : muted, PorterDuff.Mode.SRC_IN);
        icon.setScaleType(ImageView.ScaleType.CENTER);
        icon.setBackground(Theme.createCircleDrawable(dp(42), NexogramDesignUi.alpha(preferred ? accent : muted, 28)));
        row.addView(icon, dp(42), dp(42));
        LinearLayout labels = new LinearLayout(context);
        labels.setOrientation(LinearLayout.VERTICAL);
        labels.setPaddingRelative(dp(14), 0, 0, 0);
        String title = getString(hide ? R.string.NexogramForwardHide : R.string.NexogramForwardShow);
        String subtitle = getString(hide ? R.string.NexogramForwardHideInfo : R.string.NexogramForwardShowInfo);
        labels.addView(NexogramDesignUi.label(context, title, 17, foreground, true));
        TextView info = NexogramDesignUi.label(context, subtitle, 14, muted, false);
        info.setPadding(0, dp(3), 0, 0);
        labels.addView(info);
        if (preferred) {
            String badge = getString(R.string.NexogramForwardDefault);
            TextView mark = NexogramDesignUi.label(context, badge, 13, accent, true);
            mark.setPadding(0, dp(4), 0, 0);
            labels.addView(mark);
            subtitle += " " + badge;
        }
        row.addView(labels, NexogramDesignUi.weight());
        row.setContentDescription(title + ". " + subtitle);
        row.setOnClickListener(v -> {
            if (choice != null) return;
            choice = hide;
            dismiss();
        });
        return row;
    }

    @Override public void dismissInternal() {
        Boolean result = choice;
        choice = null;
        super.dismissInternal();
        if (result != null) AndroidUtilities.runOnUIThread(() -> {
            if (parent.getParentActivity() != null && parent.getParentLayout() != null
                    && parent.getParentLayout().getLastFragment() == parent) select.accept(result);
        });
    }
}
