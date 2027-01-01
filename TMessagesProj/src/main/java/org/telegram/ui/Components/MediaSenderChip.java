package org.telegram.ui.Components;

import static org.telegram.messenger.AndroidUtilities.dp;
import static org.telegram.messenger.LocaleController.getString;

import android.content.Context;
import android.graphics.PorterDuff;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.animation.DecelerateInterpolator;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import com.radolyn.ayugram.nexogram.NexogramChoiceChip;
import com.radolyn.ayugram.nexogram.NexogramDesign;
import com.radolyn.ayugram.nexogram.NexogramPalette;

import org.telegram.tlgen.TLGen_User;
import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.LocaleController;
import org.telegram.messenger.R;
import org.telegram.messenger.UserObject;
import org.telegram.tgnet.TLRPC;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Components.MediaSenderFilter.Kind;

/** Each active criterion has its own edit and reset target. */
final class MediaSenderChip extends LinearLayout {
    static final int HEIGHT = 44;
    private final Theme.ResourcesProvider resources;
    private final Pill author, type;
    private final BackupImageView avatar;
    private final ImageView icon;
    private long userId;
    private Kind kind = Kind.BOTH;
    private boolean hiding;

    MediaSenderChip(Context context, Theme.ResourcesProvider resources,
                    Runnable chooseSender, Runnable clearSender, Runnable chooseType, Runnable clearType) {
        super(context);
        this.resources = resources;
        setLayoutDirection(LocaleController.isRTL ? LAYOUT_DIRECTION_RTL : LAYOUT_DIRECTION_LTR);
        setGravity(Gravity.CENTER);
        avatar = new BackupImageView(context);
        avatar.setRoundRadius(dp(14));
        author = new Pill(context, avatar, R.string.SharedMediaResetSender, chooseSender, clearSender);
        addView(author, LayoutHelper.WRAP_CONTENT, dp(HEIGHT));
        icon = new ImageView(context);
        type = new Pill(context, icon, R.string.SharedMediaClearType, chooseType, clearType);
        addView(type, LayoutHelper.WRAP_CONTENT, dp(HEIGHT));
        setVisibility(GONE);
        updateColors();
    }

    private static final class Pill extends LinearLayout {
        final TextView label;
        final ImageView clear;

        Pill(Context context, View leading, int description, Runnable open, Runnable reset) {
            super(context);
            setGravity(Gravity.CENTER_VERTICAL);
            setPaddingRelative(dp(6), 0, 0, 0);
            leading.setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
            addView(leading, dp(28), dp(28));
            label = new TextView(context);
            label.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
            label.setTypeface(AndroidUtilities.bold());
            label.setSingleLine();
            label.setEllipsize(TextUtils.TruncateAt.END);
            label.setGravity(Gravity.CENTER_VERTICAL | Gravity.START);
            label.setPaddingRelative(dp(6), 0, 0, 0);
            addView(label, LayoutHelper.WRAP_CONTENT, dp(HEIGHT));
            setOnClickListener(v -> open.run());
            clear = new ImageView(context);
            clear.setImageResource(R.drawable.msg_close);
            clear.setScaleType(ImageView.ScaleType.CENTER);
            clear.setContentDescription(getString(description));
            clear.setOnClickListener(v -> reset.run());
            addView(clear, dp(HEIGHT), dp(HEIGHT));
        }

        void colors(int text, int fill) {
            int pressed = Theme.multAlpha(text, .14f);
            label.setTextColor(text);
            setBackground(Theme.createSimpleSelectorRoundRectDrawable(
                    dp(HEIGHT / 2), fill, NexogramDesign.blend(fill, text, .10f)));
            clear.setColorFilter(text, PorterDuff.Mode.SRC_IN);
            clear.setBackground(Theme.createSelectorDrawable(pressed, Theme.RIPPLE_MASK_CIRCLE_TO_BOUND_EDGE));
        }

        void limit(int width) {
            int value = Math.max(dp(20), width);
            if (label.getMaxWidth() != value) label.setMaxWidth(value);
        }
    }

    @Override protected void onMeasure(int widthSpec, int heightSpec) {
        int width = MeasureSpec.getSize(widthSpec);
        boolean both = author.getVisibility() == VISIBLE && type.getVisibility() == VISIBLE;
        boolean compact = both && width < dp(345);
        icon.setVisibility(compact ? GONE : VISIBLE);
        ((LayoutParams) type.getLayoutParams()).setMarginStart(both ? dp(6) : 0);
        int right = both ? (int) (width * .53f) : width;
        type.limit(right - dp(HEIGHT + (compact ? 6 : 34)));
        author.limit(width - (both ? right + dp(6) : 0) - dp(34 + HEIGHT));
        super.onMeasure(widthSpec, heightSpec);
    }

    void bind(TLGen_User user, Kind next) {
        boolean entering = getVisibility() != VISIBLE || hiding;
        boolean changedAuthor = (user == null ? 0 : user.id) != userId;
        boolean changedKind = kind != next;
        userId = user == null ? 0 : user.id;
        kind = next;
        hiding = false;
        author.setVisibility(user == null ? GONE : VISIBLE);
        if (user != null) {
            String name = UserObject.getUserName(user);
            author.label.setText(name);
            author.setContentDescription(LocaleController.formatString(R.string.SharedMediaFromName, name));
            if (entering || changedAuthor) avatar.setForUserOrChat(user, new AvatarDrawable(user));
        }
        type.setVisibility(next == Kind.BOTH ? GONE : VISIBLE);
        if (next != Kind.BOTH) {
            String name = MediaTypeChips.title(next);
            type.label.setText(name);
            type.setContentDescription(getString(R.string.SharedMediaType) + ", " + name);
            icon.setImageResource(MediaTypeChips.icon(next));
        }
        if (entering) {
            animate().cancel();
            setVisibility(VISIBLE);
            setAlpha(1);
            setTranslationY(0);
        }
        if (entering || changedKind) reveal(type);
        if (entering || changedAuthor) reveal(author);
    }

    private static void reveal(View pill) {
        if (pill.getVisibility() != VISIBLE || !NexogramChoiceChip.motionEnabled()) return;
        pill.animate().cancel();
        pill.setTranslationY(dp(5));
        pill.setAlpha(.32f);
        pill.animate().alpha(1).translationY(0).setDuration(180).setInterpolator(new DecelerateInterpolator()).start();
    }

    void hide() {
        if (getVisibility() == GONE || hiding) return;
        if (!isShown() || !NexogramChoiceChip.motionEnabled()) {
            setVisibility(GONE);
            return;
        }
        hiding = true;
        animate().alpha(0).translationY(-dp(4)).setDuration(120).withEndAction(() -> {
            if (hiding) setVisibility(GONE);
        }).start();
    }

    void updateColors() {
        int base = Theme.getColor(Theme.key_windowBackgroundWhite, resources);
        int accent = NexogramPalette.chips(Theme.getColor(Theme.key_windowBackgroundWhiteBlueText, resources), base);
        int fill = NexogramDesign.blend(base, accent, .13f);
        int text = NexogramDesign.readable(accent, fill, 4.5);
        author.colors(text, fill);
        type.colors(text, fill);
        icon.setColorFilter(text, PorterDuff.Mode.SRC_IN);
    }
}
