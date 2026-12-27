package org.telegram.ui;

import static org.telegram.messenger.AndroidUtilities.dp;
import static org.telegram.messenger.LocaleController.getString;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffColorFilter;
import android.graphics.RadialGradient;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.PopupMenu;
import android.widget.TextView;

import androidx.core.graphics.ColorUtils;

import com.radolyn.ayugram.nexogram.NexogramCollectibleCardFormatter;
import com.radolyn.ayugram.nexogram.NexogramFloorPriceHelper;
import com.radolyn.ayugram.nexogram.NexogramFloorPriceLogic;

import org.telegram.PhoneFormat.PhoneFormat;
import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.BillingController;
import org.telegram.messenger.ChatObject;
import org.telegram.messenger.Emoji;
import org.telegram.messenger.MessagesController;
import org.telegram.messenger.R;
import org.telegram.messenger.UserConfig;
import org.telegram.messenger.UserObject;
import org.telegram.messenger.browser.Browser;
import org.telegram.tgnet.TLObject;
import org.telegram.tgnet.TLRPC;
import org.telegram.tgnet.tl.TL_fragment;
import org.telegram.ui.ActionBar.BottomSheet;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Components.AvatarDrawable;
import org.telegram.ui.Components.BackupImageView;
import org.telegram.ui.Components.BulletinFactory;
import org.telegram.ui.Components.ColoredImageSpan;
import org.telegram.ui.Components.LayoutHelper;

import java.util.TimeZone;

/**
 * Collectible Username / Phone card redesigned to match the dark/profile-colored
 * collectible sheet with header glow, subtle watermark pattern, owner pill,
 * 3-row metadata table, overflow menu, and primary copy button.
 */
public class FragmentUsernameBottomSheet {

    public static final int TYPE_USERNAME = 0;
    public static final int TYPE_PHONE = 1;

    private static int resolveOwnerProfileColor(int account, TLObject owner) {
        if (owner == null) {
            return NexogramCollectibleCardFormatter.DEFAULT_CARD_BG;
        }
        int colorId = -1;
        TLRPC.EmojiStatus emojiStatus = null;
        if (owner instanceof TLRPC.User) {
            TLRPC.User u = (TLRPC.User) owner;
            colorId = UserObject.getProfileColorId(u);
            emojiStatus = u.emoji_status;
        } else if (owner instanceof TLRPC.Chat) {
            TLRPC.Chat c = (TLRPC.Chat) owner;
            colorId = ChatObject.getProfileColorId(c);
            emojiStatus = c.emoji_status;
        }
        int collectibleBg = 0;
        boolean hasCollectible = false;
        try {
            MessagesController.PeerColor collectibleColor = MessagesController.PeerColor.fromCollectible(emojiStatus);
            if (collectibleColor != null) {
                collectibleBg = collectibleColor.getBgColor1(true);
                hasCollectible = collectibleBg != 0;
            }
        } catch (Throwable ignored) {
        }
        int profileBg = 0;
        boolean hasProfile = false;
        if (colorId >= 0) {
            try {
                MessagesController.PeerColors colors = MessagesController.getInstance(account).profilePeerColors;
                if (colors != null) {
                    MessagesController.PeerColor pc = colors.getColor(colorId);
                    if (pc != null) {
                        profileBg = pc.getBgColor1(true);
                        hasProfile = profileBg != 0;
                    }
                }
            } catch (Throwable ignored) {
            }
        }
        return NexogramCollectibleCardFormatter.resolveCardBaseColorWithCollectible(
                hasCollectible, collectibleBg, hasProfile, profileBg
        );
    }

    public static void open(
            Context context,
            int type,
            String name,
            TLObject owner,
            TL_fragment.TL_collectibleInfo info,
            Theme.ResourcesProvider resourcesProvider
    ) {
        if (type != TYPE_USERNAME && type != TYPE_PHONE) {
            return;
        }
        final int account = UserConfig.selectedAccount;
        final boolean isUsername = type == TYPE_USERNAME;
        final int baseColor = resolveOwnerProfileColor(account, owner);
        final int sheetDarkBottom = ColorUtils.blendARGB(baseColor, Color.BLACK, 0.55f);
        final int cardSurface = ColorUtils.setAlphaComponent(Color.WHITE, 14);
        final int cardBorder = ColorUtils.setAlphaComponent(Color.WHITE, 28);
        final int dividerColor = ColorUtils.setAlphaComponent(Color.WHITE, 22);
        final int textPrimary = 0xFFFFFFFF;
        final int textSecondary = ColorUtils.setAlphaComponent(Color.WHITE, 175);
        final int pillBg = ColorUtils.setAlphaComponent(Color.WHITE, 30);
        final int accentBlue = 0xFF3390EC;

        BottomSheet sheet = new BottomSheet(context, false, resourcesProvider);
        sheet.setBackgroundColor(sheetDarkBottom);
        sheet.fixNavigationBar(sheetDarkBottom);

        // Root card with rounded top corners
        FrameLayout root = new FrameLayout(context) {
            private final Paint bgPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
            private final Paint patternPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
            private final Path clipPath = new Path();
            private final Path iconPath = new Path();
            private final RectF rectF = new RectF();
            private int lastW = -1;
            private int lastH = -1;

            @Override
            protected void dispatchDraw(Canvas canvas) {
                int w = getWidth();
                int h = getHeight();
                if (w > 0 && h > 0) {
                    float rad = dp(24);
                    clipPath.reset();
                    rectF.set(0, 0, w, h + rad);
                    clipPath.addRoundRect(rectF, rad, rad, Path.Direction.CW);
                    canvas.save();
                    canvas.clipPath(clipPath);

                    if (lastW != w || lastH != h) {
                        lastW = w;
                        lastH = h;
                    }
                    // Base vertical gradient from owner's exact profile color (or obsidian default)
                    bgPaint.setShader(new LinearGradient(
                            0, 0, 0, h,
                            baseColor,
                            sheetDarkBottom,
                            Shader.TileMode.CLAMP
                    ));
                    canvas.drawRect(0, 0, w, h, bgPaint);

                    // Subtle top radial highlight behind @username
                    float glowCenterY = Math.min(h * 0.25f, dp(115));
                    bgPaint.setShader(new RadialGradient(
                            w / 2f, glowCenterY, Math.max(w * 0.65f, dp(220)),
                            ColorUtils.setAlphaComponent(Color.WHITE, 34),
                            Color.TRANSPARENT,
                            Shader.TileMode.CLAMP
                    ));
                    canvas.drawRect(0, 0, w, Math.min(h, dp(280)), bgPaint);
                    bgPaint.setShader(null);

                    // Faint collectible watermark icons around the header
                    drawWatermarkPattern(canvas, w, Math.min(h, dp(250)), patternPaint, iconPath);
                    canvas.restore();
                }
                super.dispatchDraw(canvas);
            }
        };
        root.setWillNotDraw(false);

        final String ownerName;
        final String ownerHandle;
        if (owner instanceof TLRPC.User) {
            TLRPC.User u = (TLRPC.User) owner;
            ownerName = UserObject.getUserName(u);
            ownerHandle = u.username != null ? u.username : "";
        } else if (owner instanceof TLRPC.Chat) {
            TLRPC.Chat c = (TLRPC.Chat) owner;
            ownerName = c.title != null ? c.title : "";
            ownerHandle = c.username != null ? c.username : "";
        } else {
            ownerName = "";
            ownerHandle = "";
        }

        final String formattedName = isUsername ? name : PhoneFormat.getInstance().format("+" + name);
        final String headline = NexogramCollectibleCardFormatter.formatHeadline(isUsername, formattedName);
        final String subtitle = NexogramCollectibleCardFormatter.formatSubtitle(isUsername);
        final String assignedText = NexogramCollectibleCardFormatter.formatAssignedLabel(ownerName);
        final String ownerRowVal = NexogramCollectibleCardFormatter.formatOwnerValue(ownerHandle, ownerName, info != null ? info.url : "");
        final String dateRowVal = NexogramCollectibleCardFormatter.formatPurchaseDate(info != null ? info.purchase_date : 0, TimeZone.getDefault());
        final String money = info != null ? BillingController.getInstance().formatCurrency(info.amount, info.currency) : "";
        final String cryptoMoney = info != null ? BillingController.getInstance().formatCurrency(info.crypto_amount, info.crypto_currency) : "";
        final String priceRowText = NexogramCollectibleCardFormatter.formatPrice(cryptoMoney, money);
        final String copyTarget = isUsername
                ? (MessagesController.getInstance(account).linkPrefix + "/" + name)
                : PhoneFormat.getInstance().format("+" + name);

        Runnable copyAction = () -> {
            AndroidUtilities.addToClipboard(copyTarget);
            if (!isUsername) {
                BulletinFactory.of(sheet.getContainer(), resourcesProvider).createCopyBulletin(getString(R.string.PhoneCopied)).show();
            } else {
                BulletinFactory.of(sheet.getContainer(), resourcesProvider).createCopyLinkBulletin().show();
            }
        };

        LinearLayout content = new LinearLayout(context);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(dp(18), dp(26), dp(18), dp(20));

        // Headline: @username
        TextView headlineTv = new TextView(context);
        headlineTv.setText(headline);
        headlineTv.setTextColor(textPrimary);
        headlineTv.setTextSize(TypedValue.COMPLEX_UNIT_DIP, isUsername ? 31 : 25);
        headlineTv.setTypeface(AndroidUtilities.bold());
        headlineTv.setGravity(Gravity.CENTER);
        headlineTv.setSingleLine(true);
        headlineTv.setEllipsize(TextUtils.TruncateAt.END);
        content.addView(headlineTv, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, Gravity.CENTER_HORIZONTAL, 34, 8, 34, 6));

        // Subtitle: Коллекционный юзернейм
        TextView subtitleTv = new TextView(context);
        subtitleTv.setText(subtitle);
        subtitleTv.setTextColor(textSecondary);
        subtitleTv.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 14.5f);
        subtitleTv.setGravity(Gravity.CENTER);
        content.addView(subtitleTv, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, Gravity.CENTER_HORIZONTAL, 16, 0, 16, 14));

        // Pill chip: [avatar] Привязан к <ownerName>
        LinearLayout chip = new LinearLayout(context);
        chip.setOrientation(LinearLayout.HORIZONTAL);
        chip.setGravity(Gravity.CENTER_VERTICAL);
        chip.setPadding(dp(4), dp(4), dp(12), dp(4));
        GradientDrawable chipBg = new GradientDrawable();
        chipBg.setCornerRadius(dp(18));
        chipBg.setColor(pillBg);
        chipBg.setStroke(Math.max(1, dp(0.6f)), cardBorder);
        chip.setBackground(chipBg);

        BackupImageView avatarView = new BackupImageView(context);
        avatarView.setRoundRadius(dp(12));
        AvatarDrawable avatarDrawable = new AvatarDrawable();
        avatarDrawable.setInfo(owner);
        avatarView.setForUserOrChat(owner, avatarDrawable);
        chip.addView(avatarView, LayoutHelper.createLinear(24, 24, Gravity.CENTER_VERTICAL, 0, 0, 8, 0));

        TextView chipTv = new TextView(context);
        chipTv.setTextColor(textPrimary);
        chipTv.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 13.5f);
        chipTv.setTypeface(AndroidUtilities.bold());
        chipTv.setSingleLine(true);
        chipTv.setEllipsize(TextUtils.TruncateAt.END);
        chipTv.setText(Emoji.replaceEmoji(assignedText, chipTv.getPaint().getFontMetricsInt(), false));
        chip.addView(chipTv, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT, Gravity.CENTER_VERTICAL));

        content.addView(chip, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT, Gravity.CENTER_HORIZONTAL, 20, 0, 20, 24));

        // Bordered 3-row metadata table
        LinearLayout table = new LinearLayout(context);
        table.setOrientation(LinearLayout.VERTICAL);
        GradientDrawable tableBg = new GradientDrawable();
        tableBg.setCornerRadius(dp(16));
        tableBg.setColor(cardSurface);
        tableBg.setStroke(Math.max(1, dp(1)), cardBorder);
        table.setBackground(tableBg);

        addTableRow(context, table, "Владелец", ownerRowVal, textPrimary, textSecondary, false, null, dividerColor);
        addTableDivider(context, table, dividerColor);
        addTableRow(context, table, "Куплен", dateRowVal, textPrimary, textSecondary, false, null, dividerColor);
        addTableDivider(context, table, dividerColor);

        CharSequence priceDisplay = priceRowText;
        if (!"Не указано".equals(priceRowText) && !TextUtils.isEmpty(cryptoMoney)) {
            SpannableStringBuilder ssb = new SpannableStringBuilder();
            ColoredImageSpan tonSpan = new ColoredImageSpan(R.drawable.mini_gram_16);
            tonSpan.recolorDrawable = false;
            tonSpan.setWidth(dp(14));
            ssb.append(" ");
            ssb.setSpan(tonSpan, 0, 1, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            ssb.append(" ").append(priceRowText);
            priceDisplay = ssb;
        }
        addTableRow(context, table, "Цена покупки", priceDisplay, textPrimary, textSecondary, true, null, dividerColor);
        addTableDivider(context, table, dividerColor);
        final String fragmentPageUrl = NexogramFloorPriceLogic.buildFragmentUrl(isUsername, name);
        final TextView floorValTv = addTableRow(context, table, "Floor-цена", "Проверка...", textPrimary, textSecondary, true,
                fragmentPageUrl != null ? v -> Browser.openUrl(context, fragmentPageUrl) : null, dividerColor);
        NexogramFloorPriceHelper.fetchFragmentFloorPrice(isUsername, name, floorText -> {
            if (floorValTv != null) {
                floorValTv.setText(floorText);
            }
        });

        if (info != null && !TextUtils.isEmpty(info.url)) {
            table.setOnClickListener(v -> Browser.openUrl(context, info.url));
        }

        content.addView(table, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 0, 0, 18));

        // Primary blue full-width button
        TextView primaryBtn = new TextView(context);
        primaryBtn.setText(NexogramCollectibleCardFormatter.formatPrimaryButtonLabel(isUsername));
        primaryBtn.setTextColor(Color.WHITE);
        primaryBtn.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 15);
        primaryBtn.setTypeface(AndroidUtilities.bold());
        primaryBtn.setGravity(Gravity.CENTER);
        primaryBtn.setBackground(Theme.createSimpleSelectorRoundRectDrawable(
                dp(14), accentBlue, ColorUtils.blendARGB(accentBlue, Color.BLACK, 0.16f)));
        primaryBtn.setOnClickListener(v -> {
            copyAction.run();
            sheet.dismiss();
        });
        content.addView(primaryBtn, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, 48, 0, 0, 0, 4));

        root.addView(content, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));

        // Overflow menu button (⋮) top-right
        ImageView menuBtn = new ImageView(context);
        menuBtn.setScaleType(ImageView.ScaleType.CENTER);
        menuBtn.setImageResource(R.drawable.ic_ab_other);
        menuBtn.setColorFilter(new PorterDuffColorFilter(ColorUtils.setAlphaComponent(Color.WHITE, 210), PorterDuff.Mode.SRC_IN));
        menuBtn.setBackground(Theme.createSelectorDrawable(ColorUtils.setAlphaComponent(Color.WHITE, 30), Theme.RIPPLE_MASK_CIRCLE_20DP));
        menuBtn.setOnClickListener(v -> {
            PopupMenu popup = new PopupMenu(context, v);
            popup.getMenu().add(0, 1, 0, NexogramCollectibleCardFormatter.formatPrimaryButtonLabel(isUsername));
            if (info != null && !TextUtils.isEmpty(info.url)) {
                popup.getMenu().add(0, 2, 1, getString(R.string.FragmentUsernameOpen));
            }
            popup.setOnMenuItemClickListener(item -> {
                if (item.getItemId() == 1) {
                    copyAction.run();
                    sheet.dismiss();
                    return true;
                } else if (item.getItemId() == 2 && info != null && !TextUtils.isEmpty(info.url)) {
                    Browser.openUrl(context, info.url);
                    return true;
                }
                return false;
            });
            popup.show();
        });
        root.addView(menuBtn, LayoutHelper.createFrame(40, 40, Gravity.TOP | Gravity.RIGHT, 0, 10, 8, 0));

        sheet.setCustomView(root);
        sheet.show();
    }

    private static TextView addTableRow(
            Context context,
            LinearLayout table,
            String label,
            CharSequence value,
            int textPrimary,
            int textSecondary,
            boolean boldValue,
            View.OnClickListener onClick,
            int dividerColor
    ) {
        LinearLayout row = new LinearLayout(context);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setMinimumHeight(dp(44));
        if (onClick != null) {
            row.setOnClickListener(onClick);
        }

        TextView labelTv = new TextView(context);
        labelTv.setText(label);
        labelTv.setTextColor(textPrimary);
        labelTv.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 14);
        labelTv.setTypeface(AndroidUtilities.bold());
        labelTv.setPadding(dp(14), dp(10), dp(10), dp(10));
        row.addView(labelTv, new LinearLayout.LayoutParams(0, LayoutHelper.WRAP_CONTENT, 0.38f));

        View vDiv = new View(context);
        vDiv.setBackgroundColor(dividerColor);
        row.addView(vDiv, new LinearLayout.LayoutParams(Math.max(1, dp(0.8f)), LayoutHelper.MATCH_PARENT));

        TextView valueTv = new TextView(context);
        valueTv.setText(value);
        valueTv.setTextColor(ColorUtils.setAlphaComponent(textPrimary, 232));
        valueTv.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 14);
        if (boldValue) {
            valueTv.setTypeface(Typeface.DEFAULT_BOLD);
        }
        valueTv.setPadding(dp(14), dp(10), dp(14), dp(10));
        valueTv.setSingleLine(true);
        valueTv.setEllipsize(TextUtils.TruncateAt.END);
        row.addView(valueTv, new LinearLayout.LayoutParams(0, LayoutHelper.WRAP_CONTENT, 0.62f));

        table.addView(row, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));
        return valueTv;
    }

    private static void addTableDivider(Context context, LinearLayout table, int color) {
        View d = new View(context);
        d.setBackgroundColor(color);
        table.addView(d, new LinearLayout.LayoutParams(LayoutHelper.MATCH_PARENT, Math.max(1, dp(0.8f))));
    }

    private static void drawWatermarkPattern(Canvas c, int w, int h, Paint p, Path path) {
        p.setStyle(Paint.Style.FILL);
        float[][] points = new float[][]{
                {0.10f, 0.22f, 10f, 0f, 22f},
                {0.20f, 0.56f, 9f, 1f, 18f},
                {0.15f, 0.78f, 7f, 2f, 16f},
                {0.31f, 0.28f, 6f, 2f, 14f},
                {0.50f, 0.14f, 11f, 0f, 26f},
                {0.73f, 0.26f, 6f, 2f, 15f},
                {0.84f, 0.54f, 10f, 1f, 20f},
                {0.76f, 0.76f, 8f, 0f, 18f},
                {0.89f, 0.30f, 7f, 2f, 15f},
                {0.50f, 0.86f, 8f, 1f, 16f}
        };
        for (float[] pt : points) {
            float cx = w * pt[0];
            float cy = h * pt[1];
            float r = dp(pt[2]);
            int kind = (int) pt[3];
            p.setColor(ColorUtils.setAlphaComponent(Color.WHITE, (int) pt[4]));
            path.reset();
            if (kind == 0) {
                // Diamond
                path.moveTo(cx, cy - r);
                path.lineTo(cx + r * 0.85f, cy);
                path.lineTo(cx, cy + r);
                path.lineTo(cx - r * 0.85f, cy);
                path.close();
            } else if (kind == 1) {
                // Minimal paper plane
                path.moveTo(cx - r, cy + r * 0.1f);
                path.lineTo(cx + r, cy - r * 0.6f);
                path.lineTo(cx + r * 0.2f, cy + r * 0.8f);
                path.lineTo(cx - r * 0.1f, cy + r * 0.2f);
                path.close();
            } else {
                // 4-point star / sparkle
                float ir = r * 0.35f;
                path.moveTo(cx, cy - r);
                path.lineTo(cx + ir, cy - ir);
                path.lineTo(cx + r, cy);
                path.lineTo(cx + ir, cy + ir);
                path.lineTo(cx, cy + r);
                path.lineTo(cx - ir, cy + ir);
                path.lineTo(cx - r, cy);
                path.lineTo(cx - ir, cy - ir);
                path.close();
            }
            c.drawPath(path, p);
        }
    }
}
