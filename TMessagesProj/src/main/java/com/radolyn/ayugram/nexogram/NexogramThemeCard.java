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
import static org.telegram.messenger.AndroidUtilities.dp;
import static com.radolyn.ayugram.nexogram.NexogramDesign.*;

final class NexogramThemeCard {
    static void paste(Context context, NexogramDesignStudio studio) {
        LinearLayout body = new LinearLayout(context);
        body.setOrientation(LinearLayout.VERTICAL);
        body.setPadding(dp(20), 0, dp(20), dp(8));
        EditText input = new EditText(context);
        input.setHint("Ссылка nexogram://theme/…");
        input.setTextColor(NexogramDesignUi.text());
        input.setHintTextColor(NexogramDesignUi.secondary());
        input.setSingleLine();
        input.setInputType(android.text.InputType.TYPE_CLASS_TEXT | android.text.InputType.TYPE_TEXT_VARIATION_URI);
        input.setImeOptions(android.view.inputmethod.EditorInfo.IME_ACTION_DONE);
        input.setMinHeight(dp(52));
        body.addView(input, -1, -2);
        AlertDialog dialog = new AlertDialog.Builder(context).setTitle("Импорт темы").setView(body)
                .setNegativeButton("Отмена", null)
                .setPositiveButton("Предпросмотр", null).create();
        action(body, "Сканировать QR-код", () -> {
            dialog.dismiss();
            studio.scanTheme();
        });
        action(body, "Выбрать QR из галереи", () -> {
            dialog.dismiss();
            studio.pickThemeImage();
        });
        if (studio.showDialog(dialog) == null) return;
        View preview = dialog.getButton(android.content.DialogInterface.BUTTON_POSITIVE);
        preview.setOnClickListener(v -> {
            NexogramThemeShare theme = NexogramThemeShare.decode(input.getText().toString().trim());
            if (theme == null) {
                input.setError("Нужна полная ссылка на тему NexoGram версии 1");
                input.requestFocus();
                return;
            }
            dialog.dismiss();
            studio.importTheme(theme);
        });
        input.setOnEditorActionListener((v, action, event) ->
                action == android.view.inputmethod.EditorInfo.IME_ACTION_DONE && preview.performClick());
    }

    static void compare(NexogramDesignStudio studio, NexogramStudioSession session) {
        Context context = studio.getParentActivity();
        if (context == null) return;
        LinearLayout body = new LinearLayout(context);
        body.setOrientation(LinearLayout.VERTICAL);
        body.setPadding(dp(20), 0, dp(20), 0);
        sample(body, "Сейчас", NexogramConfig.getDesign(), NexogramConfig.getExpressiveShape());
        sample(body, "После применения", session.value(), session.shape());
        studio.showDialog(new AlertDialog.Builder(context).setView(body)
                .setPositiveButton("Вернуться в Студию", null).create());
    }

    private static void sample(LinearLayout parent, String label, NexogramDesign design, Shape shape) {
        Context context = parent.getContext();
        TextView heading = NexogramDesignUi.label(context, label + " · " + shape.titleRu, 15,
                Theme.getColor(Theme.key_dialogTextBlack), true);
        heading.setPadding(0, dp(12), 0, dp(8));
        parent.addView(heading, -1, -2);
        NexogramDesignPreview preview = new NexogramDesignPreview(context);
        preview.bind(design, NexogramStudioSession.Section.CHAT, shape);
        parent.addView(preview, -1, dp(176));
    }

    static void show(Context context, NexogramDesign design, Shape shape) {
        String link = NexogramThemeShare.encode(design, shape);
        String title = (design.preset() == null ? "NexoGram" : design.preset().title) + " · " + shape.titleRu;
        LinearLayout body = new LinearLayout(context);
        body.setOrientation(LinearLayout.VERTICAL);
        body.setPadding(dp(24), 0, dp(24), dp(8));
        ImageView card = new ImageView(context);
        card.setContentDescription(title);
        card.setAdjustViewBounds(true);
        card.setScaleType(ImageView.ScaleType.FIT_CENTER);
        body.addView(card, -1, dp(264));
        action(body, "Скопировать ссылку", () -> {
            AndroidUtilities.addToClipboard(link);
            NexogramPng.toast(context, "Ссылка скопирована");
        });
        action(body, "Сохранить QR-карточку", () ->
                NexogramPng.export(context, "NexoTheme", true, () -> render(design, title, link)));
        action(body, "Поделиться QR-карточкой", () ->
                NexogramPng.export(context, "NexoTheme", false, () -> render(design, title, link)));
        action(body, "Отправить", () -> NexogramPng.send(context, new Intent(Intent.ACTION_SEND)
                .setType("text/plain").putExtra(Intent.EXTRA_TEXT, link)));
        new AlertDialog.Builder(context).setTitle("Поделиться темой").setView(body)
                .setNegativeButton("Закрыть", null).show();
        org.telegram.messenger.Utilities.globalQueue.postRunnable(() -> {
            try {
                Bitmap bitmap = render(design, title, link);
                AndroidUtilities.runOnUIThread(() -> card.setImageBitmap(bitmap));
            } catch (RuntimeException error) {
                NexogramPng.toast(context, "Не удалось создать QR-код");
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
