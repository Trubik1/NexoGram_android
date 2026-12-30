package com.radolyn.ayugram.nexogram;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.os.Build;
import android.util.TypedValue;
import android.view.Gravity;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.core.content.FileProvider;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.ApplicationLoader;
import org.telegram.messenger.FileLoader;
import org.telegram.messenger.MessageObject;
import org.telegram.ui.ActionBar.Theme;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.text.SimpleDateFormat;
import java.util.Arrays;
import java.util.Date;
import java.util.Locale;

/**
 * Anti-TTL: automatically saves self-destructing (ttl_seconds > 0) photos,
 * videos, and round video messages into a local persistent vault folder.
 */
public final class NexogramAntiTtlHelper {

    private NexogramAntiTtlHelper() {
    }

    public static File getTtlDir() {
        Context ctx = ApplicationLoader.applicationContext;
        File dir = new File(ctx.getFilesDir(), "nexogram_ttl");
        if (!dir.exists()) {
            //noinspection ResultOfMethodCallIgnored
            dir.mkdirs();
        }
        return dir;
    }

    public static int getSavedCount() {
        File[] files = getTtlDir().listFiles();
        return files != null ? files.length : 0;
    }

    public static void saveIfTtl(MessageObject msg) {
        if (msg == null || msg.messageOwner == null) {
            return;
        }
        int mediaTtl = msg.messageOwner.media != null ? msg.messageOwner.media.ttl_seconds : 0;
        int ownerTtl = msg.messageOwner.ttl;
        if (!NexogramSpyPolicy.shouldSaveAntiTtl(NexogramConfig.isAntiTtlEnabled(), mediaTtl, ownerTtl)) {
            return;
        }
        new Thread(() -> {
            try {
                FileLoader fl = FileLoader.getInstance(msg.currentAccount);
                String attachPath = msg.messageOwner.attachPath;
                File attachFile = attachPath != null && !attachPath.isEmpty() ? new File(attachPath) : null;
                File baseFile = fl.getPathToMessage(msg.messageOwner);
                if ((baseFile == null || !baseFile.exists()) && msg.getDocument() != null) {
                    File docFile = fl.getPathToAttach(msg.getDocument());
                    if (docFile != null && docFile.exists()) {
                        baseFile = docFile;
                    } else if (docFile != null) {
                        baseFile = docFile;
                    }
                }
                File encFile = baseFile != null ? new File(baseFile.getAbsolutePath() + ".enc") : null;
                String picked = NexogramSpyPolicy.pickExistingSecretPath(
                        attachFile != null ? attachFile.getAbsolutePath() : null,
                        attachFile != null && attachFile.exists() && attachFile.length() > 0,
                        baseFile != null ? baseFile.getAbsolutePath() : null,
                        baseFile != null && baseFile.exists() && baseFile.length() > 0,
                        encFile != null ? encFile.getAbsolutePath() : null,
                        encFile != null && encFile.exists() && encFile.length() > 0
                );
                if (picked == null) {
                    return;
                }
                File src = new File(picked);
                String ext = NexogramSpyPolicy.extensionForMedia(
                        src.getName(),
                        msg.isVideo() || msg.isRoundVideo(),
                        msg.isVoice()
                );
                String outName = "ttl_" + msg.getDialogId() + "_" + msg.getId() + ext;
                File dst = new File(getTtlDir(), outName);
                if (dst.exists() && dst.length() == src.length()) {
                    return;
                }
                try (FileInputStream in = new FileInputStream(src); FileOutputStream out = new FileOutputStream(dst)) {
                    byte[] buf = new byte[16384];
                    int r;
                    while ((r = in.read(buf)) != -1) {
                        out.write(buf, 0, r);
                    }
                    out.flush();
                }
                AndroidUtilities.runOnUIThread(() ->
                        Toast.makeText(ApplicationLoader.applicationContext, "Анти-TTL: медиа сохранено локально", Toast.LENGTH_SHORT).show());
            } catch (Throwable ignored) {
            }
        }, "NexogramAntiTtlSave").start();
    }

    public static void showSavedTtlDialog(Activity activity) {
        if (activity == null || activity.isFinishing() || activity.isDestroyed()) return;
        File[] files = getTtlDir().listFiles();
        if (files == null || files.length == 0) {
            AlertDialog d = new AlertDialog.Builder(activity)
                    .setTitle("Анти-TTL архив")
                    .setMessage("Пока нет сохранённых самоуничтожающихся фото или видео. Откройте любое секретное медиа в чате — оно сохранится автоматически.")
                    .setPositiveButton("Закрыть", null)
                    .create();
            d.show();
            return;
        }
        Arrays.sort(files, (a, b) -> Long.compare(b.lastModified(), a.lastModified()));

        int bgColor = Theme.getColor(Theme.key_dialogBackground);
        int cardBg = Theme.getColor(Theme.key_windowBackgroundGray);
        int textColor = Theme.getColor(Theme.key_dialogTextBlack);
        int subColor = Theme.getColor(Theme.key_dialogTextGray3);
        int accent = Theme.getColor(Theme.key_featuredStickers_addButton);
        int onAccent = Theme.getColor(Theme.key_featuredStickers_buttonText);

        LinearLayout root = new LinearLayout(activity);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(AndroidUtilities.dp(18), AndroidUtilities.dp(18), AndroidUtilities.dp(18), AndroidUtilities.dp(14));
        NexogramM3Ui.applyLiquidGlassCard(root, bgColor, Theme.multAlpha(accent, 0.25f), 28);

        TextView title = new TextView(activity);
        title.setText("Анти-TTL архив (" + files.length + ")");
        title.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 18);
        title.setTypeface(AndroidUtilities.bold());
        title.setTextColor(textColor);
        root.addView(title);

        ScrollView scroll = new ScrollView(activity);
        LinearLayout.LayoutParams scLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, AndroidUtilities.dp(280));
        scLp.topMargin = AndroidUtilities.dp(10);
        scroll.setLayoutParams(scLp);

        LinearLayout box = new LinearLayout(activity);
        box.setOrientation(LinearLayout.VERTICAL);
        SimpleDateFormat fmt = new SimpleDateFormat("dd.MM HH:mm", Locale.getDefault());

        for (File f : files) {
            LinearLayout row = new LinearLayout(activity);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(AndroidUtilities.dp(12), AndroidUtilities.dp(10), AndroidUtilities.dp(12), AndroidUtilities.dp(10));
            NexogramM3Ui.applyLiquidGlassCard(row, cardBg, Theme.multAlpha(subColor, 0.25f), 16);
            LinearLayout.LayoutParams rLp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            rLp.bottomMargin = AndroidUtilities.dp(8);
            row.setLayoutParams(rLp);

            LinearLayout info = new LinearLayout(activity);
            info.setOrientation(LinearLayout.VERTICAL);
            info.setLayoutParams(new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

            TextView nameTv = new TextView(activity);
            nameTv.setText(f.getName());
            nameTv.setTextColor(textColor);
            nameTv.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 13);
            nameTv.setTypeface(AndroidUtilities.bold());
            nameTv.setSingleLine();
            info.addView(nameTv);

            TextView metaTv = new TextView(activity);
            metaTv.setText(fmt.format(new Date(f.lastModified())) + " · " + Math.max(1L, f.length() / 1024L) + " КБ");
            metaTv.setTextColor(subColor);
            metaTv.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 11.5f);
            info.addView(metaTv);
            row.addView(info);

            TextView openBtn = new TextView(activity);
            openBtn.setText("Открыть");
            openBtn.setTextColor(onAccent);
            openBtn.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 12);
            openBtn.setTypeface(AndroidUtilities.bold());
            openBtn.setPadding(AndroidUtilities.dp(12), AndroidUtilities.dp(6), AndroidUtilities.dp(12), AndroidUtilities.dp(6));
            NexogramM3Ui.attachButtonMorph(openBtn, accent, 0, 0, 14, 7);
            openBtn.setOnClickListener(v -> openFile(activity, f));
            row.addView(openBtn);
            box.addView(row);
        }
        scroll.addView(box);
        root.addView(scroll);

        final AlertDialog[] holder = new AlertDialog[1];
        TextView closeBtn = new TextView(activity);
        closeBtn.setText("Закрыть");
        closeBtn.setGravity(Gravity.CENTER);
        closeBtn.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 14);
        closeBtn.setTypeface(AndroidUtilities.bold());
        closeBtn.setTextColor(textColor);
        closeBtn.setPadding(AndroidUtilities.dp(16), AndroidUtilities.dp(10), AndroidUtilities.dp(16), AndroidUtilities.dp(10));
        NexogramM3Ui.attachButtonMorph(closeBtn, cardBg, 0, 0, 20, 10);
        LinearLayout.LayoutParams clLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        clLp.topMargin = AndroidUtilities.dp(10);
        closeBtn.setLayoutParams(clLp);
        closeBtn.setOnClickListener(v -> {
            if (holder[0] != null) holder[0].dismiss();
        });
        root.addView(closeBtn);

        AlertDialog dlg = new AlertDialog.Builder(activity).setView(root).create();
        holder[0] = dlg;
        NexogramM3Ui.applyTransparentWindow(dlg);
        dlg.show();
    }

    private static void openFile(Activity activity, File file) {
        try {
            Uri uri = Build.VERSION.SDK_INT >= Build.VERSION_CODES.N
                    ? FileProvider.getUriForFile(activity, activity.getPackageName() + ".provider", file)
                    : Uri.fromFile(file);
            String mime = NexogramSpyPolicy.mimeTypeForFileName(file.getName());
            Intent i = new Intent(Intent.ACTION_VIEW);
            i.setDataAndType(uri, mime);
            i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            activity.startActivity(i);
        } catch (Throwable t) {
            Toast.makeText(activity, "Не удалось открыть файл", Toast.LENGTH_SHORT).show();
        }
    }
}
