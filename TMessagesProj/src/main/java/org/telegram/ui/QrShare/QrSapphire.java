package org.telegram.ui.QrShare;

import static org.telegram.messenger.AndroidUtilities.dp;
import static org.telegram.messenger.LocaleController.getString;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import androidx.core.graphics.ColorUtils;

import com.radolyn.ayugram.nexogram.NexogramConfig;
import com.radolyn.ayugram.nexogram.NexogramQrStyle;
import com.radolyn.ayugram.nexogram.NexogramQrLayout;
import com.radolyn.ayugram.nexogram.NexogramPalette;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.R;
import org.telegram.messenger.Utilities;
import org.telegram.ui.ActionBar.BaseFragment;
import org.telegram.ui.ActionBar.BottomSheet;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Components.RLottieImageView;

import java.util.ArrayList;

/** The live code, thumbnail picker and export share the very same local Lottie files. */
public final class QrSapphire {
    private QrSapphire() {}

    static int resource(NexogramQrStyle style) {
        switch (style) {
            case LAUNCH: return R.raw.nexogram_sapphire_launch;
            case COMPASS: return R.raw.nexogram_sapphire_compass;
            case ECHO: return R.raw.nexogram_sapphire_echo;
            case FOLD: return R.raw.nexogram_sapphire_fold;
            case CONSTELLATION: return R.raw.nexogram_sapphire_constellation;
            default: return R.raw.nexogram_sapphire_orbit;
        }
    }

    static boolean canAnimate() {
        return Build.VERSION.SDK_INT < 26 || ValueAnimator.areAnimatorsEnabled();
    }

    public static void show(BaseFragment parent, Utilities.Callback<NexogramQrStyle> onSelected) {
        Context context = parent.getParentActivity();
        if (context == null) return;
        Theme.ResourcesProvider provider = parent.getResourceProvider();
        int accent = NexogramPalette.chips(Theme.getColor(Theme.key_dialogTextBlue2, provider),
                Theme.getColor(Theme.key_dialogBackground, provider));
        android.content.res.Configuration config = context.getResources().getConfiguration();
        int columns = NexogramQrLayout.columns(config.screenWidthDp - 40, config.fontScale, true);
        int normal = Theme.getColor(Theme.key_dialogTextBlack, provider);
        NexogramQrStyle selected = NexogramConfig.getQrStyle();
        LinearLayout content = new LinearLayout(context);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(dp(12), dp(4), dp(12), dp(12));
        ScrollView scroll = new ScrollView(context);
        scroll.addView(content);
        BottomSheet sheet = new BottomSheet.Builder(context, false, provider)
                .setTitle(getString(R.string.NexogramQrLogo))
                .setCustomView(scroll).create();
        ArrayList<RLottieImageView> icons = new ArrayList<>();
        LinearLayout row = null;
        for (NexogramQrStyle style : NexogramQrStyle.values()) {
            if (style.ordinal() % columns == 0) {
                row = new LinearLayout(context);
                content.addView(row, ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            }
            boolean active = selected == style;
            LinearLayout tile = new LinearLayout(context);
            tile.setGravity(Gravity.CENTER_HORIZONTAL);
            tile.setOrientation(LinearLayout.VERTICAL);
            tile.setPadding(dp(2), dp(12), dp(2), dp(10));
            GradientDrawable surface = new GradientDrawable();
            surface.setCornerRadius(dp(18));
            surface.setColor(ColorUtils.setAlphaComponent(active ? accent : normal, active ? 30 : 12));
            if (active) surface.setStroke(dp(2), accent);
            tile.setBackground(surface);
            tile.setSelected(active);
            tile.setContentDescription(style.title);
            RLottieImageView icon = new RLottieImageView(context);
            icon.setAutoRepeat(true);
            icon.setAnimation(resource(style), 60, 60);
            if (canAnimate()) icon.playAnimation();
            else if (icon.getAnimatedDrawable() != null) {
                int count = icon.getAnimatedDrawable().getFramesCount();
                icon.getAnimatedDrawable().setCurrentFrame(style.frame(count));
            }
            icons.add(icon);
            tile.addView(icon, dp(60), dp(60));
            TextView title = new TextView(context);
            title.setText(style.title);
            title.setSingleLine(true);
            title.setEllipsize(android.text.TextUtils.TruncateAt.END);
            title.setTextSize(14);
            title.setTextColor(normal);
            if (active) title.setTypeface(AndroidUtilities.bold());
            title.setPadding(0, dp(6), 0, 0);
            title.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
            tile.addView(title);
            tile.setOnClickListener(v -> {
                NexogramConfig.setQrStyle(style);
                onSelected.run(style);
                sheet.dismiss();
            });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1);
            lp.setMargins(dp(4), dp(4), dp(4), dp(4));
            row.addView(tile, lp);
        }
        sheet.setOnDismissListener(() -> {
            for (RLottieImageView icon : icons) {
                icon.stopAnimation();
                if (icon.getAnimatedDrawable() != null) icon.getAnimatedDrawable().recycle(false);
            }
        });
        parent.showDialog(sheet);
    }
}
