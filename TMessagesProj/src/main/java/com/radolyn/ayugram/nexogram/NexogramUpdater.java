package com.radolyn.ayugram.nexogram;

import android.app.Activity;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.os.Build;
import android.os.Environment;
import android.text.TextUtils;
import android.widget.Toast;

import androidx.core.content.FileProvider;

import org.json.JSONObject;
import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.BuildConfig;
import org.telegram.messenger.FileLog;
import org.telegram.ui.ActionBar.AlertDialog;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;

/**
 * Проверка, фоновое скачивание и установка обновлений Nexogram APK без блокировки интерфейса.
 */
public final class NexogramUpdater {

    private static final String CHANNEL_ID = "nexogram_updater";
    private static final int NOTIFY_ID = 73040;
    private static volatile boolean checkedOnStartup = false;
    private static volatile boolean downloading = false;

    private NexogramUpdater() {
    }

    public static void checkForUpdates(Activity activity, boolean silentIfUpToDate) {
        if (activity == null) return;
        if (silentIfUpToDate && checkedOnStartup) {
            return;
        }
        String baseUrl = NexogramConfig.getCloudUrl();
        if (TextUtils.isEmpty(baseUrl)) {
            if (!silentIfUpToDate) {
                Toast.makeText(activity, "Не задан URL облачного сервера", Toast.LENGTH_SHORT).show();
            }
            return;
        }
        String checkUrl = baseUrl.replaceAll("/+$", "") + "/api/v1/app/version";
        new Thread(() -> {
            HttpURLConnection conn = null;
            try {
                conn = (HttpURLConnection) new URL(checkUrl).openConnection();
                conn.setRequestMethod("GET");
                conn.setConnectTimeout(10000);
                conn.setReadTimeout(15000);
                String token = NexogramConfig.getCloudToken();
                if (!TextUtils.isEmpty(token)) {
                    conn.setRequestProperty("Authorization", "Bearer " + token);
                }
                int code = conn.getResponseCode();
                if (code >= 400) {
                    if (!silentIfUpToDate) {
                        AndroidUtilities.runOnUIThread(() ->
                                Toast.makeText(activity, "Сервер обновлений вернул HTTP " + code, Toast.LENGTH_SHORT).show());
                    }
                    return;
                }
                checkedOnStartup = true;
                String raw;
                try (InputStream is = conn.getInputStream(); ByteArrayOutputStream os = new ByteArrayOutputStream()) {
                    byte[] buf = new byte[4096];
                    int r;
                    while ((r = is.read(buf)) != -1) os.write(buf, 0, r);
                    raw = new String(os.toByteArray(), StandardCharsets.UTF_8);
                }
                JSONObject json = new JSONObject(raw);
                int remoteCode = json.optInt("versionCode", 0);
                String remoteName = json.optString("versionName", "13.2.2");
                String downloadUrl = json.optString("downloadUrl", "");
                String changelog = json.optString("changelog", "Доступна новая сборка Nexogram.");
                if (downloadUrl.startsWith("/")) {
                    downloadUrl = baseUrl.replaceAll("/+$", "") + downloadUrl;
                }
                String finalUrl = downloadUrl;
                int localCode = BuildConfig.VERSION_CODE;

                AndroidUtilities.runOnUIThread(() -> {
                    if (activity.isFinishing()) return;
                    if (remoteCode > localCode && !TextUtils.isEmpty(finalUrl)) {
                        showM3UpdateDialog(activity, remoteName, remoteCode, changelog, finalUrl);
                    } else if (!silentIfUpToDate) {
                        Toast.makeText(activity, "Установлена актуальная версия (#" + localCode + ")", Toast.LENGTH_SHORT).show();
                    }
                });
            } catch (Throwable t) {
                FileLog.e(t);
                if (!silentIfUpToDate) {
                    AndroidUtilities.runOnUIThread(() ->
                            Toast.makeText(activity, "Ошибка проверки обновлений: " + t.getMessage(), Toast.LENGTH_SHORT).show());
                }
            } finally {
                if (conn != null) conn.disconnect();
            }
        }, "NexogramUpdater").start();
    }

    private static void showM3UpdateDialog(Activity activity, String remoteName, int remoteCode, String changelog, String downloadUrl) {
        int bgColor = org.telegram.ui.ActionBar.Theme.getColor(org.telegram.ui.ActionBar.Theme.key_dialogBackground);
        int textColor = org.telegram.ui.ActionBar.Theme.getColor(org.telegram.ui.ActionBar.Theme.key_dialogTextBlack);
        int subColor = org.telegram.ui.ActionBar.Theme.getColor(org.telegram.ui.ActionBar.Theme.key_dialogTextGray3);
        int accentColor = org.telegram.ui.ActionBar.Theme.getColor(org.telegram.ui.ActionBar.Theme.key_featuredStickers_addButton);
        int onAccentColor = org.telegram.ui.ActionBar.Theme.getColor(org.telegram.ui.ActionBar.Theme.key_featuredStickers_buttonText);
        int pillBgColor = org.telegram.ui.ActionBar.Theme.getColor(org.telegram.ui.ActionBar.Theme.key_windowBackgroundGray);

        android.widget.LinearLayout root = new android.widget.LinearLayout(activity);
        root.setOrientation(android.widget.LinearLayout.VERTICAL);
        int p = AndroidUtilities.dp(22f);
        root.setPadding(p, AndroidUtilities.dp(20f), p, AndroidUtilities.dp(16f));
        NexogramM3Ui.applyLiquidGlassCard(root, bgColor, org.telegram.ui.ActionBar.Theme.multAlpha(accentColor, 0.25f), 28);

        android.widget.TextView badge = new android.widget.TextView(activity);
        badge.setText("Обновление • " + remoteName + " (#" + remoteCode + ")");
        badge.setTextSize(12f);
        badge.setTypeface(AndroidUtilities.bold());
        badge.setTextColor(accentColor);
        android.graphics.drawable.GradientDrawable badgeBg = new android.graphics.drawable.GradientDrawable();
        badgeBg.setColor(pillBgColor);
        badgeBg.setCornerRadius(AndroidUtilities.dp(999f));
        badge.setBackground(badgeBg);
        badge.setPadding(AndroidUtilities.dp(12f), AndroidUtilities.dp(5f), AndroidUtilities.dp(12f), AndroidUtilities.dp(5f));
        android.widget.LinearLayout.LayoutParams badgeLp = new android.widget.LinearLayout.LayoutParams(
                android.widget.LinearLayout.LayoutParams.WRAP_CONTENT, android.widget.LinearLayout.LayoutParams.WRAP_CONTENT);
        root.addView(badge, badgeLp);

        android.widget.TextView title = new android.widget.TextView(activity);
        title.setText("Доступна новая версия Nexogram");
        title.setTextSize(19f);
        title.setTypeface(AndroidUtilities.bold());
        title.setTextColor(textColor);
        title.setPadding(0, AndroidUtilities.dp(12f), 0, AndroidUtilities.dp(6f));
        root.addView(title);

        android.widget.TextView body = new android.widget.TextView(activity);
        body.setText(changelog + "\n\nЗагрузка пойдёт в фоне — вы сможете продолжать пользоваться приложением.");
        body.setTextSize(14f);
        body.setTextColor(subColor);
        body.setLineSpacing(AndroidUtilities.dp(2f), 1.0f);
        root.addView(body);

        android.widget.LinearLayout actions = new android.widget.LinearLayout(activity);
        actions.setOrientation(android.widget.LinearLayout.HORIZONTAL);
        actions.setGravity(android.view.Gravity.END | android.view.Gravity.CENTER_VERTICAL);
        actions.setPadding(0, AndroidUtilities.dp(18f), 0, 0);

        final AlertDialog[] holder = new AlertDialog[1];

        android.widget.TextView btnLater = new android.widget.TextView(activity);
        btnLater.setText("Позже");
        btnLater.setTextSize(14f);
        btnLater.setTypeface(AndroidUtilities.bold());
        btnLater.setTextColor(subColor);
        NexogramM3Ui.attachButtonMorph(btnLater, pillBgColor, 0, 0, 22, 10);
        btnLater.setPadding(AndroidUtilities.dp(16f), AndroidUtilities.dp(10f), AndroidUtilities.dp(16f), AndroidUtilities.dp(10f));
        android.widget.LinearLayout.LayoutParams laterLp = new android.widget.LinearLayout.LayoutParams(
                android.widget.LinearLayout.LayoutParams.WRAP_CONTENT, android.widget.LinearLayout.LayoutParams.WRAP_CONTENT);
        laterLp.setMargins(0, 0, AndroidUtilities.dp(8f), 0);
        btnLater.setLayoutParams(laterLp);
        btnLater.setOnClickListener(v -> {
            if (holder[0] != null) holder[0].dismiss();
        });
        actions.addView(btnLater);

        android.widget.TextView btnDownload = new android.widget.TextView(activity);
        btnDownload.setText("Скачать в фоне");
        btnDownload.setTextSize(14f);
        btnDownload.setTypeface(AndroidUtilities.bold());
        btnDownload.setTextColor(onAccentColor);
        NexogramM3Ui.attachButtonMorph(btnDownload, accentColor, 0, 0, 24, 10);
        btnDownload.setPadding(AndroidUtilities.dp(20f), AndroidUtilities.dp(10f), AndroidUtilities.dp(20f), AndroidUtilities.dp(10f));
        btnDownload.setOnClickListener(v -> {
            if (holder[0] != null) holder[0].dismiss();
            downloadAndInstall(activity, downloadUrl);
        });
        actions.addView(btnDownload);
        root.addView(actions);

        AlertDialog dlg = new AlertDialog.Builder(activity)
                .setView(root)
                .create();
        holder[0] = dlg;
        NexogramM3Ui.applyTransparentWindow(dlg);
        dlg.show();
    }

    public static void downloadAndInstall(Activity activity, String downloadUrl) {
        if (activity == null || TextUtils.isEmpty(downloadUrl)) return;
        if (downloading) {
            Toast.makeText(activity, "Обновление уже скачивается в фоне (смотрите уведомление)", Toast.LENGTH_SHORT).show();
            return;
        }
        downloading = true;
        Context appCtx = activity.getApplicationContext();
        Toast.makeText(activity, "Загрузка обновления в фоне — можно пользоваться Nexogram", Toast.LENGTH_SHORT).show();
        updateProgressNotification(appCtx, 0, true);

        new Thread(() -> {
            File tmpFile = null;
            HttpURLConnection conn = null;
            try {
                File dir = appCtx.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS);
                if (dir == null) dir = appCtx.getCacheDir();
                tmpFile = new File(dir, "nexogram-update.apk.tmp");
                File apkFile = new File(dir, "nexogram-update.apk");

                conn = (HttpURLConnection) new URL(downloadUrl).openConnection();
                conn.setInstanceFollowRedirects(true);
                conn.setConnectTimeout(15000);
                conn.setReadTimeout(60000);
                String token = NexogramConfig.getCloudToken();
                if (!TextUtils.isEmpty(token)) {
                    conn.setRequestProperty("Authorization", "Bearer " + token);
                }
                int code = conn.getResponseCode();
                if (code < 200 || code >= 300) {
                    throw new IllegalStateException("HTTP " + code);
                }
                long len = conn.getContentLengthLong();
                long total = 0;
                try (InputStream is = conn.getInputStream(); FileOutputStream fos = new FileOutputStream(tmpFile)) {
                    byte[] buf = new byte[32768];
                    int r;
                    int lastPct = -1;
                    while ((r = is.read(buf)) != -1) {
                        fos.write(buf, 0, r);
                        total += r;
                        if (len > 0) {
                            int pct = (int) Math.min(100L, (total * 100L) / len);
                            if (pct != lastPct && (pct % 5 == 0 || pct == 100)) {
                                lastPct = pct;
                                updateProgressNotification(appCtx, pct, false);
                            }
                        }
                    }
                    fos.flush();
                }
                if (total <= 0 || (len > 0 && total != len)) {
                    throw new IllegalStateException("Загрузка прервана (" + total + "/" + len + " байт)");
                }
                if (apkFile.exists()) {
                    //noinspection ResultOfMethodCallIgnored
                    apkFile.delete();
                }
                if (!tmpFile.renameTo(apkFile)) {
                    throw new IllegalStateException("Не удалось сохранить APK");
                }
                downloading = false;
                showReadyNotification(appCtx, apkFile);
                AndroidUtilities.runOnUIThread(() -> {
                    if (!activity.isFinishing()) {
                        installApk(activity, apkFile);
                    }
                });
            } catch (Throwable t) {
                downloading = false;
                if (tmpFile != null && tmpFile.exists()) {
                    //noinspection ResultOfMethodCallIgnored
                    tmpFile.delete();
                }
                FileLog.e(t);
                cancelNotification(appCtx);
                AndroidUtilities.runOnUIThread(() ->
                        Toast.makeText(appCtx, "Ошибка загрузки обновления: " + t.getMessage(), Toast.LENGTH_LONG).show());
            } finally {
                if (conn != null) conn.disconnect();
            }
        }, "NexogramApkDownload").start();
    }

    private static NotificationManager ensureChannel(Context ctx) {
        NotificationManager nm = (NotificationManager) ctx.getSystemService(Context.NOTIFICATION_SERVICE);
        if (nm != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            NotificationChannel ch = new NotificationChannel(CHANNEL_ID, "Обновления Nexogram", NotificationManager.IMPORTANCE_LOW);
            ch.setShowBadge(false);
            nm.createNotificationChannel(ch);
        }
        return nm;
    }

    private static void updateProgressNotification(Context ctx, int pct, boolean indeterminate) {
        try {
            NotificationManager nm = ensureChannel(ctx);
            if (nm == null) return;
            Notification.Builder b = Build.VERSION.SDK_INT >= Build.VERSION_CODES.O
                    ? new Notification.Builder(ctx, CHANNEL_ID)
                    : new Notification.Builder(ctx);
            b.setSmallIcon(android.R.drawable.stat_sys_download)
                    .setContentTitle("Загрузка обновления Nexogram")
                    .setContentText(indeterminate ? "Подготовка..." : (pct + "%"))
                    .setOngoing(true)
                    .setOnlyAlertOnce(true)
                    .setProgress(100, pct, indeterminate);
            nm.notify(NOTIFY_ID, b.build());
        } catch (Throwable ignored) {
        }
    }

    private static void showReadyNotification(Context ctx, File apkFile) {
        try {
            NotificationManager nm = ensureChannel(ctx);
            if (nm == null) return;
            Intent intent = buildInstallIntent(ctx, apkFile);
            int flags = PendingIntent.FLAG_UPDATE_CURRENT | (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M ? PendingIntent.FLAG_IMMUTABLE : 0);
            PendingIntent pi = PendingIntent.getActivity(ctx, 0, intent, flags);
            Notification.Builder b = Build.VERSION.SDK_INT >= Build.VERSION_CODES.O
                    ? new Notification.Builder(ctx, CHANNEL_ID)
                    : new Notification.Builder(ctx);
            b.setSmallIcon(android.R.drawable.stat_sys_download_done)
                    .setContentTitle("Обновление Nexogram готово")
                    .setContentText("Нажмите, чтобы установить")
                    .setAutoCancel(true)
                    .setContentIntent(pi);
            nm.notify(NOTIFY_ID, b.build());
        } catch (Throwable ignored) {
        }
    }

    private static void cancelNotification(Context ctx) {
        try {
            NotificationManager nm = (NotificationManager) ctx.getSystemService(Context.NOTIFICATION_SERVICE);
            if (nm != null) nm.cancel(NOTIFY_ID);
        } catch (Throwable ignored) {
        }
    }

    private static Intent buildInstallIntent(Context ctx, File apkFile) {
        Uri uri = Build.VERSION.SDK_INT >= Build.VERSION_CODES.N
                ? FileProvider.getUriForFile(ctx, ctx.getPackageName() + ".provider", apkFile)
                : Uri.fromFile(apkFile);
        Intent intent = new Intent(Intent.ACTION_VIEW);
        intent.setDataAndType(uri, "application/vnd.android.package-archive");
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_GRANT_READ_URI_PERMISSION);
        return intent;
    }

    private static void installApk(Activity activity, File apkFile) {
        try {
            activity.startActivity(buildInstallIntent(activity, apkFile));
        } catch (Throwable t) {
            FileLog.e(t);
            Toast.makeText(activity, "Не удалось открыть установщик: " + t.getMessage(), Toast.LENGTH_LONG).show();
        }
    }
}
