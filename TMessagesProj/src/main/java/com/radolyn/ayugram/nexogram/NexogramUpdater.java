package com.radolyn.ayugram.nexogram;

import android.app.Activity;
import android.app.Dialog;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RadialGradient;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.RenderEffect;
import android.graphics.Shader;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Environment;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.PixelCopy;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowManager;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.core.content.FileProvider;
import androidx.core.graphics.ColorUtils;

import org.json.JSONObject;
import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.BuildConfig;
import org.telegram.messenger.FileLog;
import org.telegram.ui.ActionBar.Theme;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.RandomAccessFile;
import java.lang.ref.WeakReference;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.Locale;

/**
 * OTA updates for Nexogram with:
 * - True frosted Liquid Glass update dialog (backdrop blur + specular rim + live controls)
 * - Floating in-app progress pill when the dialog is minimized
 * - HTTP Range resume (.part file), auto-retry on network drops, pause/resume/cancel
 * - Cached finished APK so closing the dialog or notification never forces re-download
 */
public final class NexogramUpdater {

    private static final String CHANNEL_ID = "nexogram_updater";
    private static final int NOTIFY_ID = 73040;
    private static final String PREFS_NAME = "nexogram_updater_prefs";
    private static final String KEY_TOTAL_PREFIX = "total_bytes_";
    private static final String PILL_TAG = "nexogram_update_floating_pill";

    private static final NexogramUpdateState STATE = new NexogramUpdateState();
    private static volatile boolean checkedOnStartup = false;
    private static volatile boolean pauseRequested = false;
    private static volatile boolean cancelRequested = false;
    private static volatile Thread workerThread = null;
    private static volatile HttpURLConnection activeConn = null;
    private static volatile int activeGeneration = 0;

    private static WeakReference<Activity> currentActivityRef = new WeakReference<>(null);
    private static WeakReference<Dialog> activeDialogRef = new WeakReference<>(null);
    private static WeakReference<UpdateDialogViews> dialogViewsRef = new WeakReference<>(null);
    private static WeakReference<FloatingPillViews> pillViewsRef = new WeakReference<>(null);

    private NexogramUpdater() {
    }

    public static void checkForUpdates(Activity activity, boolean silentIfUpToDate) {
        if (activity == null) return;
        currentActivityRef = new WeakReference<>(activity);
        restoreFloatingPillIfNeeded(activity);

        // If a download is already running/paused/ready for a newer version, show it immediately.
        NexogramUpdateState.Snapshot cur = STATE.snapshot();
        if (cur.versionCode > BuildConfig.VERSION_CODE && cur.isActiveOrSaved() && !silentIfUpToDate) {
            showLiquidGlassUpdateDialog(activity);
            return;
        }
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
        Context appCtx = activity.getApplicationContext();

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
                String remoteName = json.optString("versionName", "13.4.6");
                String downloadUrl = json.optString("downloadUrl", "");
                String changelog = json.optString("changelog", "Доступна новая сборка Nexogram.");
                if (downloadUrl.startsWith("/")) {
                    downloadUrl = baseUrl.replaceAll("/+$", "") + downloadUrl;
                }
                int localCode = BuildConfig.VERSION_CODE;
                String finalUrl = downloadUrl;

                AndroidUtilities.runOnUIThread(() -> {
                    if (activity.isFinishing()) return;
                    if (remoteCode > localCode && !TextUtils.isEmpty(finalUrl)) {
                        syncStateWithDisk(appCtx, remoteCode, remoteName, changelog, finalUrl);
                        cleanupOlderDownloads(appCtx, remoteCode);
                        showLiquidGlassUpdateDialog(activity);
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
        }, "NexogramUpdaterCheck").start();
    }

    private static File getDownloadDir(Context ctx) {
        File dir = ctx.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS);
        if (dir == null) dir = ctx.getCacheDir();
        if (!dir.exists()) {
            //noinspection ResultOfMethodCallIgnored
            dir.mkdirs();
        }
        return dir;
    }

    private static File getFinalApkFile(Context ctx, int versionCode) {
        return new File(getDownloadDir(ctx), "nexogram-update-" + versionCode + ".apk");
    }

    private static File getPartApkFile(Context ctx, int versionCode) {
        return new File(getDownloadDir(ctx), "nexogram-update-" + versionCode + ".apk.part");
    }

    private static SharedPreferences prefs(Context ctx) {
        return ctx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
    }

    private static long getSavedTotalBytes(Context ctx, int versionCode) {
        return prefs(ctx).getLong(KEY_TOTAL_PREFIX + versionCode, 0L);
    }

    private static void saveTotalBytes(Context ctx, int versionCode, long totalBytes) {
        if (totalBytes > 0L) {
            prefs(ctx).edit().putLong(KEY_TOTAL_PREFIX + versionCode, totalBytes).apply();
        }
    }

    private static void clearSavedTotalBytes(Context ctx, int versionCode) {
        prefs(ctx).edit().remove(KEY_TOTAL_PREFIX + versionCode).apply();
    }

    private static void cleanupOlderDownloads(Context ctx, int keepVersionCode) {
        try {
            File[] files = getDownloadDir(ctx).listFiles();
            if (files == null) return;
            String keepApk = "nexogram-update-" + keepVersionCode + ".apk";
            String keepPart = keepApk + ".part";
            for (File f : files) {
                String n = f.getName();
                if (n.startsWith("nexogram-update-") && !n.equals(keepApk) && !n.equals(keepPart)) {
                    //noinspection ResultOfMethodCallIgnored
                    f.delete();
                }
            }
        } catch (Throwable ignored) {
        }
    }

    private static void syncStateWithDisk(Context ctx, int remoteCode, String remoteName, String changelog, String downloadUrl) {
        STATE.setRelease(remoteCode, remoteName, changelog, downloadUrl);
        NexogramUpdateState.Snapshot snap = STATE.snapshot();
        if (snap.status == NexogramUpdateState.Status.DOWNLOADING || snap.status == NexogramUpdateState.Status.RETRYING) {
            return;
        }
        File finalApk = getFinalApkFile(ctx, remoteCode);
        long savedTotal = getSavedTotalBytes(ctx, remoteCode);
        if (finalApk.exists() && finalApk.length() > 1024 * 1024
                && (savedTotal <= 0L || finalApk.length() == savedTotal)) {
            STATE.markReady(finalApk.getAbsolutePath(), finalApk.length());
            return;
        }
        File partApk = getPartApkFile(ctx, remoteCode);
        if (partApk.exists() && partApk.length() > 0L) {
            STATE.restorePartial(partApk.length(), savedTotal);
        }
    }

    private static void restoreFloatingPillIfNeeded(Activity activity) {
        NexogramUpdateState.Snapshot snap = STATE.snapshot();
        if (snap.versionCode > BuildConfig.VERSION_CODE && snap.isActiveOrSaved() && activeDialogRef.get() == null) {
            showOrUpdateFloatingPill(activity, snap);
        }
    }

    public static void downloadAndInstall(Activity activity, String downloadUrl) {
        if (activity == null || TextUtils.isEmpty(downloadUrl)) return;
        currentActivityRef = new WeakReference<>(activity);
        NexogramUpdateState.Snapshot snap = STATE.snapshot();
        if (snap.versionCode <= 0) {
            STATE.setRelease(BuildConfig.VERSION_CODE + 1, "latest", "Доступна новая сборка Nexogram.", downloadUrl);
        }
        startOrResumeDownload(activity);
    }

    public static void startOrResumeDownload(Activity activity) {
        if (activity == null) return;
        currentActivityRef = new WeakReference<>(activity);
        Context appCtx = activity.getApplicationContext();
        NexogramUpdateState.Snapshot snap = STATE.snapshot();
        if (snap.status == NexogramUpdateState.Status.READY && !TextUtils.isEmpty(snap.apkPath)) {
            File apk = new File(snap.apkPath);
            if (apk.exists()) {
                installApk(activity, apk);
                return;
            }
            STATE.resetToIdle();
        }
        if (workerThread != null && workerThread.isAlive()) {
            pauseRequested = false;
            cancelRequested = false;
            notifyUi();
            return;
        }

        final int versionCode = snap.versionCode;
        final String downloadUrl = snap.downloadUrl;
        if (TextUtils.isEmpty(downloadUrl)) {
            STATE.markError("Не задан URL загрузки");
            notifyUi();
            return;
        }

        File finalApk = getFinalApkFile(appCtx, versionCode);
        File partApk = getPartApkFile(appCtx, versionCode);
        long savedTotal = getSavedTotalBytes(appCtx, versionCode);
        if (finalApk.exists() && finalApk.length() > 1024 * 1024
                && (savedTotal <= 0L || finalApk.length() == savedTotal)) {
            STATE.markReady(finalApk.getAbsolutePath(), finalApk.length());
            showReadyNotification(appCtx, finalApk);
            notifyUi();
            installApk(activity, finalApk);
            return;
        }

        pauseRequested = false;
        cancelRequested = false;
        final int gen = ++activeGeneration;
        long initialPartial = partApk.exists() ? partApk.length() : 0L;
        STATE.markDownloading(initialPartial, savedTotal);
        updateProgressNotification(appCtx, STATE.snapshot());
        notifyUi();

        Thread t = new Thread(() -> runDownloadLoop(appCtx, versionCode, downloadUrl, finalApk, partApk, gen),
                "NexogramApkDownload-" + gen);
        workerThread = t;
        t.start();
    }

    public static void pauseDownload(Context ctx) {
        pauseRequested = true;
        activeGeneration++;
        HttpURLConnection c = activeConn;
        if (c != null) {
            new Thread(() -> {
                try {
                    c.disconnect();
                } catch (Throwable ignored) {
                }
            }).start();
        }
        STATE.markPaused();
        if (ctx != null) {
            updateProgressNotification(ctx.getApplicationContext(), STATE.snapshot());
        }
        notifyUi();
    }

    public static void cancelDownload(Context ctx) {
        cancelRequested = true;
        pauseRequested = false;
        activeGeneration++;
        HttpURLConnection c = activeConn;
        if (c != null) {
            new Thread(() -> {
                try {
                    c.disconnect();
                } catch (Throwable ignored) {
                }
            }).start();
        }
        NexogramUpdateState.Snapshot snap = STATE.snapshot();
        if (ctx != null) {
            Context appCtx = ctx.getApplicationContext();
            File part = getPartApkFile(appCtx, snap.versionCode);
            File finalApk = getFinalApkFile(appCtx, snap.versionCode);
            if (part.exists()) {
                //noinspection ResultOfMethodCallIgnored
                part.delete();
            }
            if (finalApk.exists()) {
                //noinspection ResultOfMethodCallIgnored
                finalApk.delete();
            }
            clearSavedTotalBytes(appCtx, snap.versionCode);
            cancelNotification(appCtx);
        }
        STATE.resetToIdle();
        notifyUi();
    }

    private static void runDownloadLoop(Context appCtx, int versionCode, String downloadUrl,
                                        File finalApk, File partApk, int gen) {
        int retries = 0;
        try {
            while (gen == activeGeneration && !pauseRequested && !cancelRequested) {
                HttpURLConnection conn = null;
                try {
                    long existingBytes = partApk.exists() ? partApk.length() : 0L;
                    long knownTotal = getSavedTotalBytes(appCtx, versionCode);

                    conn = (HttpURLConnection) new URL(downloadUrl).openConnection();
                    activeConn = conn;
                    conn.setInstanceFollowRedirects(true);
                    conn.setConnectTimeout(15000);
                    conn.setReadTimeout(25000);
                    conn.setRequestProperty("Accept-Encoding", "identity");
                    String token = NexogramConfig.getCloudToken();
                    if (!TextUtils.isEmpty(token)) {
                        conn.setRequestProperty("Authorization", "Bearer " + token);
                    }
                    String rangeHeader = NexogramUpdateState.buildRangeHeader(existingBytes);
                    if (rangeHeader != null) {
                        conn.setRequestProperty("Range", rangeHeader);
                    }

                    int code = conn.getResponseCode();
                    if (code == 416 && existingBytes > 0L && knownTotal > 0L && existingBytes >= knownTotal) {
                        finalizeApk(appCtx, partApk, finalApk, existingBytes, gen);
                        return;
                    }
                    if (code < 200 || code >= 300) {
                        throw new IOException("HTTP " + code);
                    }

                    long startOffset = NexogramUpdateState.resolveStartOffset(code, existingBytes);
                    long totalBytes = knownTotal;
                    if (code == 206) {
                        long fromRange = NexogramUpdateState.parseContentRangeTotal(conn.getHeaderField("Content-Range"));
                        if (fromRange > 0L) {
                            totalBytes = fromRange;
                        } else if (conn.getContentLengthLong() > 0L) {
                            totalBytes = startOffset + conn.getContentLengthLong();
                        }
                    } else {
                        long cl = conn.getContentLengthLong();
                        if (cl > 0L) {
                            totalBytes = cl;
                        }
                    }
                    if (totalBytes > 0L) {
                        saveTotalBytes(appCtx, versionCode, totalBytes);
                    }

                    STATE.markDownloading(startOffset, totalBytes);
                    notifyUi();

                    long written = startOffset;
                    long speedWindowStart = SystemClock.uptimeMillis();
                    long speedWindowBytes = 0L;
                    long lastUiUpdate = 0L;
                    int lastNotifyPct = -1;

                    try (InputStream is = conn.getInputStream();
                         RandomAccessFile raf = new RandomAccessFile(partApk, "rw")) {
                        if (startOffset == 0L) {
                            raf.setLength(0L);
                        }
                        raf.seek(startOffset);

                        byte[] buf = new byte[32768];
                        int r;
                        while (gen == activeGeneration && !pauseRequested && !cancelRequested
                                && (r = is.read(buf)) != -1) {
                            raf.write(buf, 0, r);
                            written += r;
                            speedWindowBytes += r;
                            retries = 0; // Reset retry budget as soon as data flows again

                            long now = SystemClock.uptimeMillis();
                            if (now - lastUiUpdate >= 160L || (totalBytes > 0L && written >= totalBytes)) {
                                long dtMs = Math.max(1L, now - speedWindowStart);
                                long speed = (speedWindowBytes * 1000L) / dtMs;
                                if (dtMs >= 1500L) {
                                    speedWindowStart = now;
                                    speedWindowBytes = 0L;
                                }
                                STATE.updateProgress(written, totalBytes, speed);
                                notifyUi();
                                lastUiUpdate = now;

                                int pct = NexogramUpdateState.computePercent(written, totalBytes);
                                if (pct != lastNotifyPct && (pct % 2 == 0 || pct == 100)) {
                                    lastNotifyPct = pct;
                                    updateProgressNotification(appCtx, STATE.snapshot());
                                }
                            }
                        }
                        raf.getFD().sync();
                    }

                    if (gen != activeGeneration || pauseRequested || cancelRequested) {
                        if (pauseRequested && !cancelRequested) {
                            STATE.markPaused();
                            updateProgressNotification(appCtx, STATE.snapshot());
                            notifyUi();
                        }
                        return;
                    }

                    if (totalBytes > 0L && written < totalBytes) {
                        throw new IOException("Соединение оборвалось (" + written + "/" + totalBytes + ")");
                    }
                    finalizeApk(appCtx, partApk, finalApk, written, gen);
                    return;
                } catch (IOException io) {
                    if (gen != activeGeneration || pauseRequested || cancelRequested) {
                        return;
                    }
                    retries++;
                    if (retries > NexogramUpdateState.MAX_AUTO_RETRIES) {
                        STATE.markError(io.getMessage() != null ? io.getMessage() : "Нет связи с сервером");
                        updateProgressNotification(appCtx, STATE.snapshot());
                        notifyUi();
                        return;
                    }
                    long delay = NexogramUpdateState.retryBackoffMs(retries);
                    STATE.markRetrying(retries, io.getMessage());
                    updateProgressNotification(appCtx, STATE.snapshot());
                    notifyUi();
                    sleepInterruptibly(delay, gen);
                } finally {
                    activeConn = null;
                    if (conn != null) conn.disconnect();
                }
            }
        } catch (Throwable t) {
            FileLog.e(t);
            if (gen == activeGeneration && !pauseRequested && !cancelRequested) {
                STATE.markError(t.getMessage() != null ? t.getMessage() : "Ошибка загрузки");
                notifyUi();
            }
        } finally {
            if (workerThread == Thread.currentThread()) {
                workerThread = null;
            }
        }
    }

    private static void finalizeApk(Context appCtx, File partApk, File finalApk, long sizeBytes, int gen) {
        if (gen != activeGeneration || cancelRequested) return;
        if (finalApk.exists()) {
            //noinspection ResultOfMethodCallIgnored
            finalApk.delete();
        }
        if (!partApk.renameTo(finalApk)) {
            STATE.markError("Не удалось сохранить APK");
            notifyUi();
            return;
        }
        STATE.markReady(finalApk.getAbsolutePath(), sizeBytes);
        showReadyNotification(appCtx, finalApk);
        notifyUi();
        AndroidUtilities.runOnUIThread(() -> {
            Activity act = currentActivityRef.get();
            if (act != null && !act.isFinishing() && activeDialogRef.get() == null) {
                Toast.makeText(act, "Обновление Nexogram скачано — нажмите «Установить»", Toast.LENGTH_SHORT).show();
            }
        });
    }

    private static void sleepInterruptibly(long delayMs, int gen) {
        long end = SystemClock.uptimeMillis() + delayMs;
        while (gen == activeGeneration && !pauseRequested && !cancelRequested && SystemClock.uptimeMillis() < end) {
            try {
                Thread.sleep(100L);
            } catch (InterruptedException ignored) {
                return;
            }
        }
    }

    // -------------------------------------------------------------------------
    // UI: True frosted Liquid Glass update dialog + floating in-app pill
    // -------------------------------------------------------------------------

    private static void notifyUi() {
        AndroidUtilities.runOnUIThread(() -> {
            NexogramUpdateState.Snapshot snap = STATE.snapshot();
            UpdateDialogViews dv = dialogViewsRef.get();
            if (dv != null && activeDialogRef.get() != null && activeDialogRef.get().isShowing()) {
                dv.bind(snap);
                hideFloatingPill(currentActivityRef.get());
            } else {
                Activity act = currentActivityRef.get();
                if (act != null && !act.isFinishing()) {
                    if (snap.isActiveOrSaved()) {
                        showOrUpdateFloatingPill(act, snap);
                    } else {
                        hideFloatingPill(act);
                    }
                }
            }
        });
    }

    private static void showLiquidGlassUpdateDialog(Activity activity) {
        if (activity == null || activity.isFinishing()) return;
        Dialog existing = activeDialogRef.get();
        if (existing != null && existing.isShowing()) {
            UpdateDialogViews dv = dialogViewsRef.get();
            if (dv != null) dv.bind(STATE.snapshot());
            return;
        }
        hideFloatingPill(activity);

        boolean isDark = ColorUtils.calculateLuminance(Theme.getColor(Theme.key_dialogBackground)) < 0.45;
        NexogramUpdateState.Snapshot initial = STATE.snapshot();

        // Full-screen card wrapper centered with outer margin so backdrop shadow/glass breathes cleanly
        FrameLayout screenRoot = new FrameLayout(activity);
        screenRoot.setClipChildren(false);
        screenRoot.setClipToPadding(false);
        int sidePad = AndroidUtilities.dp(22f);
        screenRoot.setPadding(sidePad, AndroidUtilities.dp(24f), sidePad, AndroidUtilities.dp(24f));

        // Rounded Liquid Glass card container
        FrameLayout glassCard = new FrameLayout(activity);
        glassCard.setClipToOutline(true);
        final float cardRadius = AndroidUtilities.dpf2(28f);
        glassCard.setOutlineProvider(new android.view.ViewOutlineProvider() {
            @Override
            public void getOutline(View view, android.graphics.Outline outline) {
                outline.setRoundRect(0, 0, view.getWidth(), view.getHeight(), cardRadius);
            }
        });

        // 1) Real blurred snapshot of the Activity window right behind the card
        ImageView blurBackdrop = new ImageView(activity);
        blurBackdrop.setScaleType(ImageView.ScaleType.CENTER_CROP);
        blurBackdrop.setVisibility(View.INVISIBLE);
        glassCard.addView(blurBackdrop, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        // 2) Frosted Liquid Glass tint + specular gradient + crisp reflective rim
        View glassOverlay = new LiquidGlassSurfaceView(activity, cardRadius, isDark);
        glassCard.addView(glassOverlay, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        // 3) Card content
        LinearLayout content = new LinearLayout(activity);
        content.setOrientation(LinearLayout.VERTICAL);
        int padH = AndroidUtilities.dp(20f);
        content.setPadding(padH, AndroidUtilities.dp(20f), padH, AndroidUtilities.dp(18f));

        // Top row: pill badge + gradient download icon + minimize button
        LinearLayout topRow = new LinearLayout(activity);
        topRow.setOrientation(LinearLayout.HORIZONTAL);
        topRow.setGravity(Gravity.CENTER_VERTICAL);

        LinearLayout badgeWrap = new LinearLayout(activity);
        badgeWrap.setOrientation(LinearLayout.HORIZONTAL);
        badgeWrap.setGravity(Gravity.CENTER_VERTICAL);
        GradientDrawable badgeBg = new GradientDrawable();
        badgeBg.setColor(isDark ? 0x26FFFFFF : 0x66FFFFFF);
        badgeBg.setStroke(Math.max(1, AndroidUtilities.dp(0.8f)), isDark ? 0x33FFFFFF : 0x44000000);
        badgeBg.setCornerRadius(AndroidUtilities.dp(999f));
        badgeWrap.setBackground(badgeBg);
        badgeWrap.setPadding(AndroidUtilities.dp(10f), AndroidUtilities.dp(5f), AndroidUtilities.dp(12f), AndroidUtilities.dp(5f));

        View dot = new View(activity);
        GradientDrawable dotBg = new GradientDrawable();
        dotBg.setShape(GradientDrawable.OVAL);
        dotBg.setColor(0xFF3FA4FF);
        dot.setBackground(dotBg);
        LinearLayout.LayoutParams dotLp = new LinearLayout.LayoutParams(AndroidUtilities.dp(7f), AndroidUtilities.dp(7f));
        dotLp.setMargins(0, 0, AndroidUtilities.dp(7f), 0);
        badgeWrap.addView(dot, dotLp);

        TextView badge = new TextView(activity);
        badge.setText("NEXOGRAM  •  " + initial.versionName + " (#" + initial.versionCode + ")");
        badge.setTextSize(11f);
        badge.setLetterSpacing(0.05f);
        badge.setTypeface(AndroidUtilities.bold());
        badge.setTextColor(isDark ? 0xFFE6EDF7 : 0xFF1E293B);
        badgeWrap.addView(badge);
        topRow.addView(badgeWrap, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        topRow.addView(new View(activity), new LinearLayout.LayoutParams(0, 1, 1f));

        View heroIcon = createUpdateHeroIconView(activity);
        topRow.addView(heroIcon, new LinearLayout.LayoutParams(AndroidUtilities.dp(26f), AndroidUtilities.dp(26f)));
        content.addView(topRow);

        // Title
        TextView title = new TextView(activity);
        title.setText("Доступно обновление");
        title.setTextSize(22f);
        title.setTypeface(AndroidUtilities.bold());
        title.setTextColor(isDark ? 0xFFFFFFFF : 0xFF0F172A);
        title.setPadding(0, AndroidUtilities.dp(14f), 0, AndroidUtilities.dp(12f));
        content.addView(title);

        // Section label
        TextView whatsNewLbl = new TextView(activity);
        whatsNewLbl.setText("ЧТО НОВОГО");
        whatsNewLbl.setTextSize(11f);
        whatsNewLbl.setLetterSpacing(0.08f);
        whatsNewLbl.setTypeface(AndroidUtilities.bold());
        whatsNewLbl.setTextColor(isDark ? 0xAACBD5E1 : 0xAA334155);
        whatsNewLbl.setPadding(0, 0, 0, AndroidUtilities.dp(7f));
        content.addView(whatsNewLbl);

        // Changelog
        TextView body = new TextView(activity);
        body.setText(initial.changelog);
        body.setTextSize(13.5f);
        body.setTextColor(isDark ? 0xEDF1F5F9 : 0xFF1E293B);
        body.setLineSpacing(AndroidUtilities.dp(3.5f), 1.0f);
        content.addView(body);

        // Hairline glass divider
        View div = new View(activity);
        div.setBackgroundColor(isDark ? 0x26FFFFFF : 0x1F0F172A);
        LinearLayout.LayoutParams divLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, Math.max(1, AndroidUtilities.dp(1f)));
        divLp.setMargins(0, AndroidUtilities.dp(14f), 0, AndroidUtilities.dp(12f));
        content.addView(div, divLp);

        // In-app wavy progress bar (shown when active/paused/error/ready)
        NexogramM3Ui.WavyProgressView progressBar = new NexogramM3Ui.WavyProgressView(
                activity, 0xFF3FA4FF, isDark ? 0x33FFFFFF : 0x220F172A);
        LinearLayout.LayoutParams progLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, AndroidUtilities.dp(20f));
        progLp.setMargins(0, 0, 0, AndroidUtilities.dp(6f));
        content.addView(progressBar, progLp);

        // Status line + size chip
        LinearLayout metaRow = new LinearLayout(activity);
        metaRow.setOrientation(LinearLayout.HORIZONTAL);
        metaRow.setGravity(Gravity.CENTER_VERTICAL);

        TextView statusText = new TextView(activity);
        statusText.setTextSize(12f);
        statusText.setTextColor(isDark ? 0xCCB6C2D4 : 0xCC334155);
        statusText.setLineSpacing(AndroidUtilities.dp(1.5f), 1.0f);
        metaRow.addView(statusText, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        TextView sizeChip = new TextView(activity);
        sizeChip.setText("Размер: ~88 МБ");
        sizeChip.setTextSize(11f);
        sizeChip.setTypeface(AndroidUtilities.bold());
        sizeChip.setTextColor(isDark ? 0xFFE2E8F0 : 0xFF334155);
        GradientDrawable sizeBg = new GradientDrawable();
        sizeBg.setColor(isDark ? 0x24FFFFFF : 0x220F172A);
        sizeBg.setStroke(Math.max(1, AndroidUtilities.dp(0.7f)), isDark ? 0x26FFFFFF : 0x180F172A);
        sizeBg.setCornerRadius(AndroidUtilities.dp(8f));
        sizeChip.setBackground(sizeBg);
        sizeChip.setPadding(AndroidUtilities.dp(8f), AndroidUtilities.dp(4f), AndroidUtilities.dp(8f), AndroidUtilities.dp(4f));
        LinearLayout.LayoutParams sizeLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        sizeLp.setMargins(AndroidUtilities.dp(10f), 0, 0, 0);
        metaRow.addView(sizeChip, sizeLp);
        content.addView(metaRow);

        // 50/50 glass buttons
        LinearLayout actions = new LinearLayout(activity);
        actions.setOrientation(LinearLayout.HORIZONTAL);
        actions.setGravity(Gravity.CENTER_VERTICAL);
        actions.setPadding(0, AndroidUtilities.dp(16f), 0, 0);

        TextView btnSecondary = new TextView(activity);
        btnSecondary.setTextSize(14.5f);
        btnSecondary.setTypeface(AndroidUtilities.bold());
        btnSecondary.setGravity(Gravity.CENTER);
        btnSecondary.setTextColor(isDark ? 0xFFF1F5F9 : 0xFF1E293B);
        GradientDrawable secBg = new GradientDrawable();
        secBg.setColor(isDark ? 0x26FFFFFF : 0x220F172A);
        secBg.setStroke(Math.max(1, AndroidUtilities.dp(0.9f)), isDark ? 0x38FFFFFF : 0x220F172A);
        secBg.setCornerRadius(AndroidUtilities.dp(15f));
        btnSecondary.setBackground(secBg);
        actions.addView(btnSecondary, new LinearLayout.LayoutParams(0, AndroidUtilities.dp(46f), 1f));

        actions.addView(new View(activity), new LinearLayout.LayoutParams(AndroidUtilities.dp(10f), 1));

        TextView btnPrimary = new TextView(activity);
        btnPrimary.setTextSize(14.5f);
        btnPrimary.setTypeface(AndroidUtilities.bold());
        btnPrimary.setGravity(Gravity.CENTER);
        btnPrimary.setTextColor(0xFFFFFFFF);
        GradientDrawable primBg = new GradientDrawable(
                GradientDrawable.Orientation.LEFT_RIGHT,
                new int[]{0xFF28A3FF, 0xFF0A66E8}
        );
        primBg.setCornerRadius(AndroidUtilities.dp(15f));
        primBg.setStroke(Math.max(1, AndroidUtilities.dp(0.8f)), 0x44FFFFFF);
        btnPrimary.setBackground(primBg);
        actions.addView(btnPrimary, new LinearLayout.LayoutParams(0, AndroidUtilities.dp(46f), 1f));
        content.addView(actions);

        glassCard.addView(content, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        FrameLayout.LayoutParams cardLp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.CENTER);
        screenRoot.addView(glassCard, cardLp);

        Dialog dlg = new Dialog(activity);
        dlg.requestWindowFeature(Window.FEATURE_NO_TITLE);
        dlg.setContentView(screenRoot);
        dlg.setCanceledOnTouchOutside(true);

        Window win = dlg.getWindow();
        if (win != null) {
            win.setBackgroundDrawable(new ColorDrawable(0x00000000));
            win.setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            win.setDimAmount(isDark ? 0.34f : 0.28f);
            win.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                win.addFlags(WindowManager.LayoutParams.FLAG_BLUR_BEHIND);
                WindowManager.LayoutParams wlp = win.getAttributes();
                wlp.setBlurBehindRadius(AndroidUtilities.dp(24f));
                win.setAttributes(wlp);
            }
        }

        // Tapping outside dismisses only the dialog — download keeps running with the floating pill
        screenRoot.setOnClickListener(v -> dlg.dismiss());
        glassCard.setOnClickListener(v -> { /* consume */ });

        UpdateDialogViews dv = new UpdateDialogViews(activity, dlg, title, badge, progressBar, statusText, sizeChip, btnSecondary, btnPrimary, dotBg);
        activeDialogRef = new WeakReference<>(dlg);
        dialogViewsRef = new WeakReference<>(dv);
        dv.bind(initial);

        dlg.setOnDismissListener(d -> {
            if (activeDialogRef.get() == dlg) {
                activeDialogRef = new WeakReference<>(null);
                dialogViewsRef = new WeakReference<>(null);
            }
            NexogramUpdateState.Snapshot snap = STATE.snapshot();
            if (snap.isActiveOrSaved() && !activity.isFinishing()) {
                showOrUpdateFloatingPill(activity, snap);
            }
        });

        dlg.show();

        // Capture & blur the real Activity backdrop right underneath the card
        glassCard.post(() -> captureCardBackdrop(activity, glassCard, blurBackdrop));
    }

    private static void captureCardBackdrop(Activity activity, View glassCard, ImageView target) {
        if (activity == null || activity.isFinishing() || activity.getWindow() == null) return;
        if (glassCard.getWidth() <= 0 || glassCard.getHeight() <= 0) return;

        int[] loc = new int[2];
        glassCard.getLocationOnScreen(loc);
        Rect srcRect = new Rect(loc[0], loc[1], loc[0] + glassCard.getWidth(), loc[1] + glassCard.getHeight());

        int scale = 4;
        int bw = Math.max(16, glassCard.getWidth() / scale);
        int bh = Math.max(16, glassCard.getHeight() / scale);

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            try {
                Bitmap bmp = Bitmap.createBitmap(bw, bh, Bitmap.Config.ARGB_8888);
                PixelCopy.request(activity.getWindow(), srcRect, bmp, res -> {
                    if (res == PixelCopy.SUCCESS) {
                        applyFrostedBitmap(target, bmp);
                    } else {
                        bmp.recycle();
                        fallbackSnapshot(activity, srcRect, bw, bh, target);
                    }
                }, new Handler(Looper.getMainLooper()));
                return;
            } catch (Throwable ignored) {
            }
        }
        fallbackSnapshot(activity, srcRect, bw, bh, target);
    }

    private static void fallbackSnapshot(Activity activity, Rect srcRect, int bw, int bh, ImageView target) {
        try {
            View decor = activity.getWindow().getDecorView();
            Bitmap bmp = Bitmap.createBitmap(bw, bh, Bitmap.Config.ARGB_8888);
            Canvas c = new Canvas(bmp);
            float sx = (float) bw / Math.max(1, srcRect.width());
            float sy = (float) bh / Math.max(1, srcRect.height());
            c.scale(sx, sy);
            c.translate(-srcRect.left, -srcRect.top);
            decor.draw(c);
            applyFrostedBitmap(target, bmp);
        } catch (Throwable ignored) {
        }
    }

    private static void applyFrostedBitmap(ImageView target, Bitmap bmp) {
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                target.setImageBitmap(bmp);
                target.setRenderEffect(RenderEffect.createBlurEffect(22f, 22f, Shader.TileMode.CLAMP));
            } else {
                // Fast box-like downscale/upscale blur on API < 31
                Bitmap tiny = Bitmap.createScaledBitmap(bmp, Math.max(8, bmp.getWidth() / 6), Math.max(8, bmp.getHeight() / 6), true);
                Bitmap soft = Bitmap.createScaledBitmap(tiny, bmp.getWidth(), bmp.getHeight(), true);
                tiny.recycle();
                bmp.recycle();
                target.setImageBitmap(soft);
            }
            target.setAlpha(0f);
            target.setVisibility(View.VISIBLE);
            target.animate().alpha(1f).setDuration(180).start();
        } catch (Throwable ignored) {
        }
    }

    /** Custom frosted glass overlay matching the Liquid Glass update card reference. */
    private static final class LiquidGlassSurfaceView extends View {
        private final Paint fillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint sheenPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint borderPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF rect = new RectF();
        private final float radius;
        private final boolean isDark;
        private int lastW = -1;
        private int lastH = -1;

        LiquidGlassSurfaceView(Context ctx, float radius, boolean isDark) {
            super(ctx);
            this.radius = radius;
            this.isDark = isDark;
            borderPaint.setStyle(Paint.Style.STROKE);
            borderPaint.setStrokeWidth(AndroidUtilities.dpf2(1.25f));
        }

        @Override
        protected void onDraw(@NonNull Canvas canvas) {
            int w = getWidth();
            int h = getHeight();
            if (w <= 0 || h <= 0) return;

            if (w != lastW || h != lastH) {
                lastW = w;
                lastH = h;
                // Frosted translucent base (lets blurred backdrop shine through clearly!)
                fillPaint.setShader(new LinearGradient(
                        0f, 0f, 0f, h,
                        isDark ? new int[]{0x9E19202B, 0xB8141A24} : new int[]{0xB8FFFFFF, 0xCCF1F5F9},
                        null, Shader.TileMode.CLAMP));

                // Top-left Liquid Glass specular highlight
                sheenPaint.setShader(new RadialGradient(
                        w * 0.18f, h * 0.06f, Math.max(w, h) * 0.75f,
                        isDark ? new int[]{0x2E8BE9FD, 0x12FFFFFF, 0x00000000}
                               : new int[]{0x44FFFFFF, 0x14FFFFFF, 0x00FFFFFF},
                        new float[]{0f, 0.35f, 1f}, Shader.TileMode.CLAMP));

                // Crisp angled glass rim border
                borderPaint.setShader(new LinearGradient(
                        0f, 0f, w, h,
                        isDark ? new int[]{0x66FFFFFF, 0x20FFFFFF, 0x3A9BD8FF}
                               : new int[]{0xAAFFFFFF, 0x280F172A, 0x55FFFFFF},
                        new float[]{0f, 0.5f, 1f}, Shader.TileMode.CLAMP));
            }

            rect.set(0f, 0f, w, h);
            canvas.drawRoundRect(rect, radius, radius, fillPaint);
            canvas.drawRoundRect(rect, radius, radius, sheenPaint);
            float inset = borderPaint.getStrokeWidth() * 0.5f;
            rect.set(inset, inset, w - inset, h - inset);
            canvas.drawRoundRect(rect, radius - inset, radius - inset, borderPaint);
        }
    }

    private static final class UpdateDialogViews {
        final Activity activity;
        final Dialog dialog;
        final TextView title;
        final TextView badge;
        final NexogramM3Ui.WavyProgressView progressBar;
        final TextView statusText;
        final TextView sizeChip;
        final TextView btnSecondary;
        final TextView btnPrimary;
        final GradientDrawable dotBg;

        UpdateDialogViews(Activity activity, Dialog dialog, TextView title, TextView badge,
                          NexogramM3Ui.WavyProgressView progressBar, TextView statusText, TextView sizeChip,
                          TextView btnSecondary, TextView btnPrimary, GradientDrawable dotBg) {
            this.activity = activity;
            this.dialog = dialog;
            this.title = title;
            this.badge = badge;
            this.progressBar = progressBar;
            this.statusText = statusText;
            this.sizeChip = sizeChip;
            this.btnSecondary = btnSecondary;
            this.btnPrimary = btnPrimary;
            this.dotBg = dotBg;
        }

        void bind(NexogramUpdateState.Snapshot s) {
            badge.setText("NEXOGRAM  •  " + s.versionName + " (#" + s.versionCode + ")");
            statusText.setText(s.statusLine());
            if (s.totalBytes > 0L) {
                sizeChip.setText("Размер: " + NexogramUpdateState.formatMegabytes(s.totalBytes));
            } else {
                sizeChip.setText("Размер: ~88 МБ");
            }

            switch (s.status) {
                case DOWNLOADING:
                    title.setText("Загрузка обновления");
                    dotBg.setColor(0xFF3FA4FF);
                    progressBar.setVisibility(View.VISIBLE);
                    progressBar.setIndeterminate(s.totalBytes <= 0L);
                    progressBar.setProgress(s.percent() / 100f);
                    progressBar.setActive(true);
                    btnSecondary.setText("Отменить");
                    btnSecondary.setOnClickListener(v -> cancelDownload(activity));
                    btnPrimary.setText("Пауза");
                    btnPrimary.setOnClickListener(v -> pauseDownload(activity));
                    break;

                case RETRYING:
                    title.setText("Восстановление связи");
                    dotBg.setColor(0xFFF59E0B);
                    progressBar.setVisibility(View.VISIBLE);
                    progressBar.setIndeterminate(false);
                    progressBar.setProgress(s.percent() / 100f);
                    progressBar.setActive(true);
                    btnSecondary.setText("Отменить");
                    btnSecondary.setOnClickListener(v -> cancelDownload(activity));
                    btnPrimary.setText("Пауза");
                    btnPrimary.setOnClickListener(v -> pauseDownload(activity));
                    break;

                case PAUSED:
                    title.setText("Загрузка на паузе");
                    dotBg.setColor(0xFFF59E0B);
                    progressBar.setVisibility(View.VISIBLE);
                    progressBar.setIndeterminate(false);
                    progressBar.setProgress(s.percent() / 100f);
                    progressBar.setActive(false);
                    btnSecondary.setText("Отменить");
                    btnSecondary.setOnClickListener(v -> cancelDownload(activity));
                    btnPrimary.setText("Продолжить");
                    btnPrimary.setOnClickListener(v -> startOrResumeDownload(activity));
                    break;

                case READY:
                    title.setText("Обновление готово");
                    dotBg.setColor(0xFF2EE59D);
                    progressBar.setVisibility(View.VISIBLE);
                    progressBar.setIndeterminate(false);
                    progressBar.setProgress(1f);
                    progressBar.setActive(false);
                    btnSecondary.setText("Позже");
                    btnSecondary.setOnClickListener(v -> dialog.dismiss());
                    btnPrimary.setText("Установить");
                    btnPrimary.setOnClickListener(v -> {
                        File apk = TextUtils.isEmpty(s.apkPath)
                                ? getFinalApkFile(activity, s.versionCode)
                                : new File(s.apkPath);
                        if (apk.exists()) {
                            installApk(activity, apk);
                        } else {
                            cancelDownload(activity);
                            startOrResumeDownload(activity);
                        }
                    });
                    break;

                case ERROR:
                    title.setText("Ошибка загрузки");
                    dotBg.setColor(0xFFEF4444);
                    progressBar.setVisibility(s.downloadedBytes > 0L ? View.VISIBLE : View.GONE);
                    progressBar.setIndeterminate(false);
                    progressBar.setProgress(s.percent() / 100f);
                    progressBar.setActive(false);
                    btnSecondary.setText("Отменить");
                    btnSecondary.setOnClickListener(v -> cancelDownload(activity));
                    btnPrimary.setText("Повторить");
                    btnPrimary.setOnClickListener(v -> startOrResumeDownload(activity));
                    break;

                case IDLE:
                default:
                    title.setText("Доступно обновление");
                    dotBg.setColor(0xFF3FA4FF);
                    progressBar.setVisibility(View.GONE);
                    btnSecondary.setText("Позже");
                    btnSecondary.setOnClickListener(v -> dialog.dismiss());
                    btnPrimary.setText("Обновить");
                    btnPrimary.setOnClickListener(v -> startOrResumeDownload(activity));
                    break;
            }
        }
    }

    // -------------------------------------------------------------------------
    // Floating Liquid Glass in-app progress pill (shown when dialog is closed)
    // -------------------------------------------------------------------------

    private static final class FloatingPillViews {
        final View root;
        final TextView label;
        final TextView action;
        final View barFill;
        final View barTrack;

        FloatingPillViews(View root, TextView label, TextView action, View barTrack, View barFill) {
            this.root = root;
            this.label = label;
            this.action = action;
            this.barTrack = barTrack;
            this.barFill = barFill;
        }

        void bind(Activity activity, NexogramUpdateState.Snapshot s) {
            String txt;
            String actTxt;
            int accent = 0xFF3FA4FF;
            switch (s.status) {
                case DOWNLOADING:
                    txt = "Обновление • " + s.percent() + "%";
                    actTxt = "Пауза";
                    break;
                case RETRYING:
                    txt = "Повтор " + s.retryAttempt + "/5 • " + s.percent() + "%";
                    actTxt = "Пауза";
                    accent = 0xFFF59E0B;
                    break;
                case PAUSED:
                    txt = "Пауза • " + s.percent() + "%";
                    actTxt = "Пуск";
                    accent = 0xFFF59E0B;
                    break;
                case READY:
                    txt = "Обновление готово";
                    actTxt = "Установить";
                    accent = 0xFF2EE59D;
                    break;
                case ERROR:
                    txt = "Сбой • " + s.percent() + "%";
                    actTxt = "Повтор";
                    accent = 0xFFEF4444;
                    break;
                default:
                    return;
            }
            label.setText(txt);
            action.setText(actTxt);
            action.setTextColor(accent);
            barFill.setBackgroundColor(accent);

            barTrack.post(() -> {
                int tw = barTrack.getWidth();
                if (tw > 0) {
                    ViewGroup.LayoutParams lp = barFill.getLayoutParams();
                    lp.width = Math.max(AndroidUtilities.dp(4f), (int) (tw * (s.status == NexogramUpdateState.Status.READY ? 1f : s.percent() / 100f)));
                    barFill.setLayoutParams(lp);
                }
            });

            action.setOnClickListener(v -> {
                if (s.status == NexogramUpdateState.Status.DOWNLOADING || s.status == NexogramUpdateState.Status.RETRYING) {
                    pauseDownload(activity);
                } else if (s.status == NexogramUpdateState.Status.READY) {
                    File apk = TextUtils.isEmpty(s.apkPath)
                            ? getFinalApkFile(activity, s.versionCode)
                            : new File(s.apkPath);
                    if (apk.exists()) installApk(activity, apk);
                    else showLiquidGlassUpdateDialog(activity);
                } else {
                    startOrResumeDownload(activity);
                }
            });
            root.setOnClickListener(v -> showLiquidGlassUpdateDialog(activity));
        }
    }

    private static void showOrUpdateFloatingPill(Activity activity, NexogramUpdateState.Snapshot snap) {
        if (activity == null || activity.isFinishing() || activity.getWindow() == null) return;
        ViewGroup decor = (ViewGroup) activity.getWindow().getDecorView();
        FloatingPillViews existing = pillViewsRef.get();
        if (existing != null && existing.root.getParent() == decor) {
            existing.bind(activity, snap);
            existing.root.setVisibility(View.VISIBLE);
            return;
        }
        View old = decor.findViewWithTag(PILL_TAG);
        if (old != null) decor.removeView(old);

        LinearLayout pill = new LinearLayout(activity);
        pill.setTag(PILL_TAG);
        pill.setOrientation(LinearLayout.VERTICAL);
        pill.setPadding(AndroidUtilities.dp(14f), AndroidUtilities.dp(8f), AndroidUtilities.dp(14f), AndroidUtilities.dp(8f));
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(0xD6161D28);
        bg.setStroke(Math.max(1, AndroidUtilities.dp(1f)), 0x44FFFFFF);
        bg.setCornerRadius(AndroidUtilities.dp(999f));
        pill.setBackground(bg);
        pill.setElevation(AndroidUtilities.dp(10f));

        LinearLayout row = new LinearLayout(activity);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);

        TextView label = new TextView(activity);
        label.setTextSize(12.5f);
        label.setTypeface(AndroidUtilities.bold());
        label.setTextColor(0xFFFFFFFF);
        row.addView(label, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        TextView action = new TextView(activity);
        action.setTextSize(12.5f);
        action.setTypeface(AndroidUtilities.bold());
        action.setPadding(AndroidUtilities.dp(12f), AndroidUtilities.dp(2f), AndroidUtilities.dp(6f), AndroidUtilities.dp(2f));
        row.addView(action);

        TextView close = new TextView(activity);
        close.setText("✕");
        close.setTextSize(12f);
        close.setTextColor(0xAAFFFFFF);
        close.setPadding(AndroidUtilities.dp(6f), AndroidUtilities.dp(2f), 0, AndroidUtilities.dp(2f));
        close.setOnClickListener(v -> {
            if (STATE.snapshot().status == NexogramUpdateState.Status.READY) {
                hideFloatingPill(activity);
            } else {
                cancelDownload(activity);
            }
        });
        row.addView(close);
        pill.addView(row);

        FrameLayout barTrack = new FrameLayout(activity);
        barTrack.setBackgroundColor(0x33FFFFFF);
        View barFill = new View(activity);
        barTrack.addView(barFill, new FrameLayout.LayoutParams(AndroidUtilities.dp(8f), ViewGroup.LayoutParams.MATCH_PARENT));
        LinearLayout.LayoutParams barLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, AndroidUtilities.dp(3f));
        barLp.setMargins(0, AndroidUtilities.dp(5f), 0, 0);
        pill.addView(barTrack, barLp);

        FrameLayout.LayoutParams flp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT,
                Gravity.TOP | Gravity.CENTER_HORIZONTAL);
        flp.topMargin = AndroidUtilities.statusBarHeight + AndroidUtilities.dp(56f);
        decor.addView(pill, flp);

        FloatingPillViews views = new FloatingPillViews(pill, label, action, barTrack, barFill);
        pillViewsRef = new WeakReference<>(views);
        views.bind(activity, snap);
    }

    private static void hideFloatingPill(Activity activity) {
        FloatingPillViews existing = pillViewsRef.get();
        if (existing != null) {
            ViewGroup p = (ViewGroup) existing.root.getParent();
            if (p != null) p.removeView(existing.root);
            pillViewsRef = new WeakReference<>(null);
        }
        if (activity != null && activity.getWindow() != null) {
            ViewGroup decor = (ViewGroup) activity.getWindow().getDecorView();
            View old = decor.findViewWithTag(PILL_TAG);
            if (old != null) decor.removeView(old);
        }
    }

    private static View createUpdateHeroIconView(Context ctx) {
        return new View(ctx) {
            private final Paint glyphPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
            private final Path path = new Path();
            private int lastW = -1;

            {
                glyphPaint.setStyle(Paint.Style.STROKE);
                glyphPaint.setStrokeWidth(AndroidUtilities.dpf2(2.1f));
                glyphPaint.setStrokeCap(Paint.Cap.ROUND);
                glyphPaint.setStrokeJoin(Paint.Join.ROUND);
            }

            @Override
            protected void onDraw(@NonNull Canvas canvas) {
                super.onDraw(canvas);
                float w = getWidth();
                float h = getHeight();
                if (w <= 0 || h <= 0) return;
                if (lastW != (int) w) {
                    lastW = (int) w;
                    glyphPaint.setShader(new LinearGradient(
                            0f, 0f, w, h,
                            new int[]{0xFF42A5FF, 0xFF9E7BFF},
                            null, Shader.TileMode.CLAMP));
                }
                float cx = w * 0.5f;
                float cy = h * 0.5f;
                float arrowHalf = AndroidUtilities.dpf2(5.2f);
                float arrowTop = cy - AndroidUtilities.dpf2(6.5f);
                float arrowBottom = cy + AndroidUtilities.dpf2(2.0f);

                path.reset();
                path.moveTo(cx, arrowTop);
                path.lineTo(cx, arrowBottom);
                path.moveTo(cx - arrowHalf, arrowBottom - arrowHalf * 0.85f);
                path.lineTo(cx, arrowBottom);
                path.lineTo(cx + arrowHalf, arrowBottom - arrowHalf * 0.85f);

                float trayY = cy + AndroidUtilities.dpf2(6.8f);
                float trayHalf = AndroidUtilities.dpf2(7.5f);
                path.moveTo(cx - trayHalf, trayY - AndroidUtilities.dpf2(2.2f));
                path.lineTo(cx - trayHalf, trayY);
                path.lineTo(cx + trayHalf, trayY);
                path.lineTo(cx + trayHalf, trayY - AndroidUtilities.dpf2(2.2f));
                canvas.drawPath(path, glyphPaint);
            }
        };
    }

    // -------------------------------------------------------------------------
    // Notifications & APK install
    // -------------------------------------------------------------------------

    private static NotificationManager ensureChannel(Context ctx) {
        NotificationManager nm = (NotificationManager) ctx.getSystemService(Context.NOTIFICATION_SERVICE);
        if (nm != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            NotificationChannel ch = new NotificationChannel(CHANNEL_ID, "Обновления Nexogram", NotificationManager.IMPORTANCE_LOW);
            ch.setShowBadge(false);
            nm.createNotificationChannel(ch);
        }
        return nm;
    }

    private static void updateProgressNotification(Context ctx, NexogramUpdateState.Snapshot snap) {
        try {
            NotificationManager nm = ensureChannel(ctx);
            if (nm == null) return;
            Notification.Builder b = Build.VERSION.SDK_INT >= Build.VERSION_CODES.O
                    ? new Notification.Builder(ctx, CHANNEL_ID)
                    : new Notification.Builder(ctx);
            boolean ongoing = snap.status == NexogramUpdateState.Status.DOWNLOADING
                    || snap.status == NexogramUpdateState.Status.RETRYING;
            b.setSmallIcon(ongoing ? android.R.drawable.stat_sys_download : android.R.drawable.stat_sys_download_done)
                    .setContentTitle(ongoing ? "Загрузка обновления Nexogram" : "Обновление Nexogram")
                    .setContentText(snap.statusLine())
                    .setOngoing(ongoing)
                    .setOnlyAlertOnce(true)
                    .setProgress(100, snap.percent(), ongoing && snap.totalBytes <= 0L);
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
