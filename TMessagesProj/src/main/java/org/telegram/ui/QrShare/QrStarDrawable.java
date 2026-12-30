package org.telegram.ui.QrShare;

import static org.telegram.messenger.AndroidUtilities.dp;

import android.content.Context;
import android.graphics.drawable.Drawable;
import android.text.SpannableString;
import android.text.Spanned;

import androidx.vectordrawable.graphics.drawable.VectorDrawableCompat;

import org.telegram.messenger.LocaleController;
import org.telegram.messenger.R;
import org.telegram.ui.Components.ColoredImageSpan;

/** Use the same gold currency vector as Telegram Stars balances, including its original gradient. */
final class QrStarDrawable {
    private QrStarDrawable() {}

    static Drawable create(Context context, int size) {
        Drawable star = VectorDrawableCompat.create(context.getResources(), R.drawable.star_small_inner, context.getTheme());
        if (star == null) star = context.getResources().getDrawable(R.drawable.star_small_inner, context.getTheme());
        star = star.mutate();
        star.setBounds(0, 0, dp(size), dp(size));
        return star;
    }

    static CharSequence amount(Context context, long stars) {
        SpannableString price = new SpannableString("⭐\u00a0" + LocaleController.formatNumber(stars, ' '));
        ColoredImageSpan icon = new ColoredImageSpan(create(context, 18));
        icon.setSize(dp(18));
        icon.recolorDrawable = false;
        price.setSpan(icon, 0, 1, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        return price;
    }
}
