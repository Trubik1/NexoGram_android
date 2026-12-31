package com.radolyn.ayugram.nexogram;

import android.content.Context;
import android.content.Intent;
import android.graphics.*;
import android.view.Gravity;
import android.widget.*;
import com.google.zxing.qrcode.encoder.Encoder;
import com.google.zxing.qrcode.encoder.ByteMatrix;
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel;
import org.telegram.ui.ActionBar.AlertDialog;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.messenger.AndroidUtilities;
import static org.telegram.messenger.AndroidUtilities.dp;
import static com.radolyn.ayugram.nexogram.NexogramDesign.*;

final class NexogramThemeCard {
    static void paste(Context context, NexogramDesignStudio studio) {
        EditText input = new EditText(context);
        input.setHint(NexogramThemeShare.PREFIX + "…");
        input.setTextColor(NexogramDesignUi.text());
        input.setHintTextColor(NexogramDesignUi.secondary());
        input.setSingleLine();
        input.setPadding(dp(24), dp(12), dp(24), dp(12));
        new AlertDialog.Builder(context).setTitle("Импорт темы").setView(input)
                .setNegativeButton("Отмена", null)
                .setPositiveButton("Предпросмотр", (dialog, which) ->
                        studio.importLink(input.getText().toString().trim())).show();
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
        card.setMaxHeight(dp(300));
        body.addView(card, -1, -2);
        action(body, "Скопировать ссылку", () -> {
            AndroidUtilities.addToClipboard(link);
            NexogramPng.toast(context, "Ссылка скопирована");
        });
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
        ByteMatrix matrix;
        try {
            matrix = Encoder.encode(link, ErrorCorrectionLevel.M).getMatrix();
        } catch (com.google.zxing.WriterException error) {
            throw new IllegalStateException(error);
        }
        Bitmap b = Bitmap.createBitmap(900, 1080, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(b);
        int accent = d.color(Slot.ACCENT, 0xff28529a);
        int bg = d.color(Slot.WALLPAPER, blend(accent, Color.BLACK, .35f));
        c.drawColor(bg);
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setColor(Color.WHITE);
        c.drawRoundRect(48, 48, 852, 852, 48, 48, p);
        int size = matrix.getWidth(), step = 792 / (size + 8), start = 450 - size * step / 2;
        p.setColor(readable(accent, Color.WHITE, 7));
        for (int y = 0; y < size; y++) {
            for (int x = 0; x < size; x++) {
                if (matrix.get(x, y) == 1) {
                    int left = start + x * step, top = start + y * step;
                    c.drawRect(left, top, left + step, top + step, p);
                }
            }
        }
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
