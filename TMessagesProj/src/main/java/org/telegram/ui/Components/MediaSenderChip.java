package org.telegram.ui.Components;

import static org.telegram.messenger.AndroidUtilities.dp;
import static org.telegram.messenger.LocaleController.getString;

import android.content.Context;
import android.graphics.PorterDuff;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.core.graphics.ColorUtils;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.LocaleController;
import org.telegram.messenger.R;
import org.telegram.messenger.UserObject;
import org.telegram.tgnet.TLRPC;
import org.telegram.ui.ActionBar.Theme;

/** The name and the close button have independent touch targets. */
final class MediaSenderChip extends FrameLayout {
    static final int HEIGHT = 44;
    private final BackupImageView avatar;
    private final TextView label;
    private final ImageView clear;
    private final Theme.ResourcesProvider resources;
    private TLRPC.User user;

    MediaSenderChip(Context context, Theme.ResourcesProvider resources, Runnable chooseSender, Runnable clearSender) {
        super(context);
        this.resources = resources;
        setLayoutDirection(LocaleController.isRTL ? LAYOUT_DIRECTION_RTL : LAYOUT_DIRECTION_LTR);
        label = new TextView(context);
        label.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 14);
        label.setTypeface(AndroidUtilities.bold());
        label.setSingleLine();
        label.setEllipsize(TextUtils.TruncateAt.END);
        label.setGravity(Gravity.CENTER_VERTICAL | Gravity.START);
        label.setPaddingRelative(dp(44), 0, dp(4), 0);
        label.setOnClickListener(v -> chooseSender.run());
        LayoutParams textParams = LayoutHelper.createFrame(LayoutHelper.WRAP_CONTENT, HEIGHT, Gravity.START | Gravity.CENTER_VERTICAL);
        textParams.setMarginEnd(dp(HEIGHT));
        addView(label, textParams);

        avatar = new BackupImageView(context);
        avatar.setRoundRadius(dp(15));
        avatar.setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        LayoutParams avatarParams = LayoutHelper.createFrame(30, 30, Gravity.START | Gravity.CENTER_VERTICAL);
        avatarParams.setMarginStart(dp(6));
        addView(avatar, avatarParams);

        clear = new ImageView(context);
        clear.setImageResource(R.drawable.msg_close);
        clear.setScaleType(ImageView.ScaleType.CENTER);
        clear.setContentDescription(getString(R.string.SharedMediaResetSender));
        clear.setOnClickListener(v -> clearSender.run());
        addView(clear, LayoutHelper.createFrame(HEIGHT, HEIGHT, Gravity.END | Gravity.CENTER_VERTICAL));
        updateColors();
    }

    void bind(TLRPC.User user) {
        if (this.user == user) return;
        this.user = user;
        String name = UserObject.getUserName(user);
        label.setText(name);
        label.setContentDescription(LocaleController.formatString(R.string.SharedMediaFromName, name));
        avatar.setForUserOrChat(user, new AvatarDrawable(user));
    }

    void updateColors() {
        int accent = Theme.getColor(Theme.key_windowBackgroundWhiteBlueText, resources);
        int base = Theme.getColor(Theme.key_windowBackgroundWhite, resources);
        setBackground(Theme.createRoundRectDrawable(dp(HEIGHT / 2), ColorUtils.blendARGB(base, accent, .12f)));
        int pressed = Theme.multAlpha(accent, .15f);
        label.setTextColor(accent);
        label.setBackground(Theme.createSimpleSelectorRoundRectDrawable(dp(HEIGHT / 2), 0, pressed));
        clear.setColorFilter(accent, PorterDuff.Mode.SRC_IN);
        clear.setBackground(Theme.createSelectorDrawable(pressed, Theme.RIPPLE_MASK_CIRCLE_TO_BOUND_EDGE));
    }
}
