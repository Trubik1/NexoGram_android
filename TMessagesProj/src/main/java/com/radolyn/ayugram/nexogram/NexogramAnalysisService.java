package com.radolyn.ayugram.nexogram;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.os.Build;
import android.os.IBinder;
import android.os.PowerManager;

import androidx.annotation.Nullable;

import org.telegram.ui.LaunchActivity;

/**
 * Foreground-сервис с PARTIAL_WAKE_LOCK для непрерывной работы анализа/импорта чата
 * при свёрнутом приложении или выключенном экране.
 */
public class NexogramAnalysisService extends Service {

    private static final String CHANNEL_ID = "nexogram_chat_analysis";
    private static final int NOTIFY_ID = 73062;
    private static final String EXTRA_TITLE = "title";
    private static final String EXTRA_STATUS = "status";
    private static final String EXTRA_PCT = "pct";
    private static volatile boolean running = false;

    private PowerManager.WakeLock wakeLock;

    public static void startOrUpdate(Context ctx, String title, String status, int pct) {
        if (ctx == null) return;
        String safeTitle = title != null ? title : "Чат";
        String safeStatus = status != null ? status : "Загрузка...";
        int safePct = Math.max(0, Math.min(100, pct));
        if (running) {
            try {
                NotificationManager nm = (NotificationManager) ctx.getSystemService(Context.NOTIFICATION_SERVICE);
                if (nm != null) {
                    ensureChannel(ctx);
                    nm.notify(NOTIFY_ID, buildNotificationStatic(ctx, safeTitle, safeStatus, safePct));
                    return;
                }
            } catch (Throwable ignored) {}
        }
        try {
            Intent i = new Intent(ctx, NexogramAnalysisService.class);
            i.putExtra(EXTRA_TITLE, safeTitle);
            i.putExtra(EXTRA_STATUS, safeStatus);
            i.putExtra(EXTRA_PCT, safePct);
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                ctx.startForegroundService(i);
            } else {
                ctx.startService(i);
            }
        } catch (Throwable ignored) {}
    }

    public static void stop(Context ctx) {
        running = false;
        if (ctx == null) return;
        try {
            ctx.stopService(new Intent(ctx, NexogramAnalysisService.class));
        } catch (Throwable ignored) {}
    }

    @Override
    public void onCreate() {
        super.onCreate();
        try {
            PowerManager pm = (PowerManager) getSystemService(Context.POWER_SERVICE);
            if (pm != null) {
                wakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "Nexogram:ChatAnalysis");
                wakeLock.setReferenceCounted(false);
                wakeLock.acquire(30L * 60L * 1000L);
            }
        } catch (Throwable ignored) {}
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        running = true;
        String title = intent != null ? intent.getStringExtra(EXTRA_TITLE) : "Чат";
        String status = intent != null ? intent.getStringExtra(EXTRA_STATUS) : "Загрузка...";
        int pct = intent != null ? intent.getIntExtra(EXTRA_PCT, 0) : 0;
        ensureChannel(this);
        Notification notif = buildNotificationStatic(this, title, status, pct);
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                startForeground(NOTIFY_ID, notif, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC);
            } else {
                startForeground(NOTIFY_ID, notif);
            }
        } catch (Throwable ignored) {}
        return START_NOT_STICKY;
    }

    @Override
    public void onDestroy() {
        running = false;
        try {
            if (wakeLock != null && wakeLock.isHeld()) {
                wakeLock.release();
            }
        } catch (Throwable ignored) {}
        try {
            stopForeground(true);
        } catch (Throwable ignored) {}
        super.onDestroy();
    }

    @Nullable
    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }

    private static Notification buildNotificationStatic(Context ctx, String title, String status, int pct) {
        Intent open = new Intent(ctx, LaunchActivity.class);
        open.setFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        int piFlags = PendingIntent.FLAG_UPDATE_CURRENT | (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M ? PendingIntent.FLAG_IMMUTABLE : 0);
        PendingIntent pi = PendingIntent.getActivity(ctx, NOTIFY_ID, open, piFlags);

        Notification.Builder b = Build.VERSION.SDK_INT >= Build.VERSION_CODES.O
                ? new Notification.Builder(ctx, CHANNEL_ID)
                : new Notification.Builder(ctx);
        b.setSmallIcon(android.R.drawable.stat_sys_download)
                .setContentTitle("Анализ чата: " + (title != null ? title : "Чат"))
                .setContentText(pct + "% · " + (status != null ? status : ""))
                .setOngoing(true)
                .setOnlyAlertOnce(true)
                .setContentIntent(pi)
                .setProgress(100, pct, false);
        return b.build();
    }

    private static void ensureChannel(Context ctx) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            NotificationManager nm = (NotificationManager) ctx.getSystemService(Context.NOTIFICATION_SERVICE);
            if (nm != null) {
                NotificationChannel ch = new NotificationChannel(CHANNEL_ID, "Анализ чатов", NotificationManager.IMPORTANCE_LOW);
                ch.setShowBadge(false);
                nm.createNotificationChannel(ch);
            }
        }
    }
}
