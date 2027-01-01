package com.radolyn.ayugram.nexogram;

import android.content.Context;
import android.content.Intent;
import android.graphics.*;
import android.view.Gravity;
import android.view.View;
import android.widget.*;
import org.telegram.ui.ActionBar.AlertDialog;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.R;
import com.radolyn.ayugram.nexogram.NexogramStudioSession.Section;
import static org.telegram.messenger.LocaleController.getString;
import static org.telegram.messenger.AndroidUtilities.dp;
import static com.radolyn.ayugram.nexogram.NexogramDesign.*;

final class NexogramThemeCard {
    static void paste(Context context, NexogramDesignStudio studio) {
        if (context == null || studio == null) return;
        LinearLayout body = new LinearLayout(context);
        body.setOrientation(LinearLayout.VERTICAL);
        body.setPadding(dp(20), 0, dp(20), dp(8));
        EditText input = new EditText(context);
        input.setHint(getString(R.string.NexogramStudioLinkHint));
        input.setTextColor(NexogramDesignUi.text());
        input.setHintTextColor(NexogramDesignUi.secondary());
        input.setSingleLine();
        input.setInputType(android.text.InputType.TYPE_CLASS_TEXT | android.text.InputType.TYPE_TEXT_VARIATION_URI);
        input.setImeOptions(android.view.inputmethod.EditorInfo.IME_ACTION_DONE);
        input.setMinHeight(dp(52));
        body.addView(input, -1, -2);
        AlertDialog dialog = new AlertDialog.Builder(context).setTitle(getString(R.string.NexogramStudioImportTitle)).setView(body)
                .setNegativeButton(getString(R.string.Cancel), null)
                .setPositiveButton(getString(R.string.NexogramStudioOpenPreview), null).create();
        action(body, getString(R.string.NexogramStudioScan), () -> {
            dialog.dismiss();
            studio.scanTheme();
        });
        action(body, getString(R.string.NexogramStudioPickQr), () -> {
            dialog.dismiss();
            studio.pickThemeImage();
        });
        if (studio.showDialog(dialog) == null) return;
        View preview = dialog.getButton(android.content.DialogInterface.BUTTON_POSITIVE);
        preview.setOnClickListener(v -> {
            NexogramThemeShare theme = NexogramThemeShare.decode(input.getText().toString().trim());
            if (theme == null) {
                input.setError(getString(R.string.NexogramStudioNeedLink));
                input.requestFocus();
                return;
            }
            dialog.dismiss();
            studio.importTheme(theme);
        });
        input.setOnEditorActionListener((v, action, event) ->
                action == android.view.inputmethod.EditorInfo.IME_ACTION_DONE && preview.performClick());
    }

    static void compare(NexogramDesignStudio studio, NexogramStudioSession session, Section start, boolean video) {
        Context context = studio.getParentActivity();
        if (context == null) return;
        LinearLayout body = new LinearLayout(context);
        body.setOrientation(LinearLayout.VERTICAL);
        body.setPadding(dp(16), 0, dp(16), 0);
        HorizontalScrollView strip = new HorizontalScrollView(context);
        strip.setHorizontalScrollBarEnabled(false);
        LinearLayout tabs = new LinearLayout(context);
        strip.addView(tabs, -2, -2);
        body.addView(strip, -1, -2);

        NexogramDesign current = NexogramConfig.getDesign();
        Shape currentShape = NexogramConfig.getExpressiveShape();
        NexogramDesignPreview before = sample(body, getString(R.string.NexogramStudioBefore), currentShape);
        NexogramDesignPreview after = sample(body, getString(R.string.NexogramStudioAfter), session.shape());
        View.OnClickListener camera = v -> {
            boolean next = !before.isCamera();
            before.showCamera(next);
            after.showCamera(next);
        };
        before.setOnClickListener(camera);
        after.setOnClickListener(camera);
        before.showCamera(video);
        after.showCamera(video);
        for (Section page : Section.values()) {
            NexogramChoiceChip chip = new NexogramChoiceChip(context, NexogramDesignUi.label(page), 0, false);
            chip.colors(NexogramDesignUi.resolved(session.value(), Slot.CHIPS),
                    Theme.getColor(Theme.key_dialogBackground), Theme.getColor(Theme.key_dialogTextBlack));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, -2);
            lp.setMarginEnd(dp(6));
            tabs.addView(chip, lp);
            chip.setOnClickListener(v -> {
                before.bind(current, page, currentShape);
                after.bind(session.value(), page, session.shape());
                for (int i = 0; i < tabs.getChildCount(); i++) {
                    NexogramChoiceChip item = (NexogramChoiceChip) tabs.getChildAt(i);
                    item.checked(item == chip, item.isLaidOut());
                }
                boolean animate = strip.isLaidOut() && NexogramChoiceChip.motionEnabled();
                strip.post(() -> {
                    int x = chip.getLeft() - (strip.getWidth() - chip.getWidth()) / 2;
                    if (animate) strip.smoothScrollTo(x, 0);
                    else strip.scrollTo(x, 0);
                });
            });
        }
        tabs.getChildAt(start.ordinal()).callOnClick();
        studio.showDialog(new AlertDialog.Builder(context, studio.getResourceProvider()).setView(body)
                .setPositiveButton(getString(R.string.NexogramStudioBackToStudio), null).create());
    }

    private static NexogramDesignPreview sample(LinearLayout parent, String title, Shape shape) {
        Context context = parent.getContext();
        TextView heading = NexogramDesignUi.label(context, title + " · " + NexogramDesignUi.label(shape), 15,
                Theme.getColor(Theme.key_dialogTextBlack), true);
        heading.setPadding(0, dp(12), 0, dp(8));
        parent.addView(heading, -1, -2);
        NexogramDesignPreview preview = new NexogramDesignPreview(context);
        parent.addView(preview, -1, dp(166));
        return preview;
    }

    static void show(Context context, NexogramDesign design, Shape shape) {
        if (context == null || design == null || shape == null) return;
        android.app.Activity activity = AndroidUtilities.findActivity(context);
        if (activity != null && (activity.isFinishing() || activity.isDestroyed())) return;
        String link = NexogramThemeShare.encode(design, shape);
        Preset preset = design.preset();
        String title = (preset == null ? "NexoGram" : NexogramDesignUi.label(preset))
                + " · " + NexogramDesignUi.label(shape);
        LinearLayout body = new LinearLayout(context);
        body.setOrientation(LinearLayout.VERTICAL);
        body.setPadding(dp(24), 0, dp(24), dp(8));
        ImageView card = new ImageView(context);
        card.setContentDescription(title);
        card.setAdjustViewBounds(true);
        card.setScaleType(ImageView.ScaleType.FIT_CENTER);
        body.addView(card, -1, dp(264));
        action(body, getString(R.string.NexogramStudioCopyLink), () -> {
            AndroidUtilities.addToClipboard(link);
            NexogramPng.toast(context, getString(R.string.NexogramStudioLinkCopied));
        });
        action(body, getString(R.string.NexogramStudioSaveCard), () ->
                NexogramPng.export(context, "NexoTheme", true, () -> render(design, title, link)));
        action(body, getString(R.string.NexogramStudioShareCard), () ->
                NexogramPng.export(context, "NexoTheme", false, () -> render(design, title, link)));
        action(body, getString(R.string.Send), () -> NexogramPng.send(context, new Intent(Intent.ACTION_SEND)
                .setType("text/plain").putExtra(Intent.EXTRA_TEXT, link)));
        final Bitmap[] holder = new Bitmap[1];
        final boolean[] dismissed = {false};
        AlertDialog dialog = new AlertDialog.Builder(context).setTitle(getString(R.string.NexogramStudioLibraryShare)).setView(body)
                .setNegativeButton(getString(R.string.Close), null).create();
        dialog.setOnDismissListener(d -> {
            dismissed[0] = true;
            card.setImageDrawable(null);
            if (holder[0] != null && !holder[0].isRecycled()) {
                holder[0].recycle();
                holder[0] = null;
            }
        });
        dialog.show();
        org.telegram.messenger.Utilities.globalQueue.postRunnable(() -> {
            try {
                Bitmap bitmap = render(design, title, link);
                AndroidUtilities.runOnUIThread(() -> {
                    if (dismissed[0] || !dialog.isShowing()) {
                        bitmap.recycle();
                        return;
                    }
                    holder[0] = bitmap;
                    card.setImageBitmap(bitmap);
                });
            } catch (RuntimeException | OutOfMemoryError error) {
                NexogramPng.toast(context, getString(R.string.NexogramStudioQrError));
            }
        });
    }

    private static void action(LinearLayout parent, String label, Runnable action) {
        TextView button = new TextView(parent.getContext());
        button.setGravity(Gravity.CENTER);
        button.setMinHeight(dp(48));
        button.setText(label);
        button.setTextSize(16);
        button.setTextColor(Theme.getColor(Theme.key_dialogTextBlue));
        button.setBackground(Theme.createSelectorDrawable(Theme.getColor(Theme.key_listSelector), 2));
        button.setOnClickListener(v -> action.run());
        parent.addView(button, -1, -2);
    }

    private static Bitmap render(NexogramDesign d, String title, String link) {
        int accent = d.color(Slot.ACCENT, 0xff28529a);
        NexogramThemeQr qr = new NexogramThemeQr(link, accent);
        int width = NexogramThemeQr.WIDTH, margin = NexogramThemeQr.MARGIN;
        Bitmap b = Bitmap.createBitmap(width, 1080, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(b);
        int bg = d.color(Slot.WALLPAPER, blend(accent, Color.BLACK, .35f));
        c.drawColor(bg);
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setColor(Color.WHITE);
        c.drawRoundRect(margin, margin, width - margin, width - margin, 48, 48, p);
        p.setColor(qr.ink);
        qr.draw((x, y, step) -> c.drawRect(x, y, x + step, y + step, p));
        int[] inks = {d.color(Slot.INCOMING, Color.WHITE), accent, d.color(Slot.OUTGOING, accent)};
        for (int i = 0; i < inks.length; i++) {
            p.setColor(inks[i]);
            c.drawRoundRect(330 + 84*i, 900, 402 + 84*i, 924, 12, 12, p);
        }
        p.setTextAlign(Paint.Align.CENTER);
        p.setTypeface(Typeface.DEFAULT_BOLD);
        p.setColor(foreground(bg));
        p.setTextSize(54);
        p.setTextSize(54 * Math.min(1, 800 / p.measureText(title)));
        c.drawText(title, 450, 1010, p);
        return b;
    }
}
