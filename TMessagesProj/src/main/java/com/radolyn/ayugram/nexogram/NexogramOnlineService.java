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
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.os.PowerManager;

import androidx.annotation.Nullable;

import org.telegram.messenger.ApplicationLoader;
import org.telegram.messenger.UserConfig;
import org.telegram.tgnet.ConnectionsManager;
import org.telegram.tlgen.TLMethod_account_updateStatus;
import org.telegram.ui.LaunchActivity;

/**
 * Foreground-сервис с PARTIAL_WAKE_LOCK, который поддерживает статус «В сети»
 * даже при свёрнутом приложении или выключенном экране.
 */
public class NexogramOnlineService extends Service {

    private static final String CHANNEL_ID = "nexogram_always_online";
    private static final int NOTIFY_ID = 73061;
    private static final long KEEPALIVE_MS = 8_000L;
    private static volatile boolean serviceRunning = false;

    public static boolean isRunning() {
        return serviceRunning;
    }

    private final Handler handler = new Handler(Looper.getMainLooper());
    private PowerManager.WakeLock wakeLock;
    private boolean running = false;
    private volatile long lastAckMs = 0L;

    private final Runnable tick = new Runnable() {
        @Override
        public void run() {
            if (!running) return;
            if (NexogramConfig.isGhostModeEnabled() || !NexogramConfig.isAlwaysOnlineActiveNow()) {
                sendStatus(true);
                NexogramConfig.notifyStatusUpdated();
                stopSelfClean();
                return;
            }
            sendStatus(false);
            updateNotification();
            handler.postDelayed(this, KEEPALIVE_MS);
        }
    };

    public static void start(Context ctx) {
        if (ctx == null) return;
        try {
            Intent i = new Intent(ctx, NexogramOnlineService.class);
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                ctx.startForegroundService(i);
            } else {
                ctx.startService(i);
            }
        } catch (Throwable ignored) {}
    }

    public static void stop(Context ctx) {
        if (ctx == null) return;
        try {
            ctx.stopService(new Intent(ctx, NexogramOnlineService.class));
        } catch (Throwable ignored) {}
    }

    @Override
    public void onCreate() {
        super.onCreate();
        try {
            PowerManager pm = (PowerManager) getSystemService(Context.POWER_SERVICE);
            if (pm != null) {
                wakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "Nexogram:AlwaysOnline");
                wakeLock.setReferenceCounted(false);
            }
        } catch (Throwable ignored) {}
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        if (NexogramConfig.isGhostModeEnabled() || !NexogramConfig.isAlwaysOnlineActiveNow()) {
            stopSelfClean();
            return START_NOT_STICKY;
        }
        Notification notif = buildNotification();
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                startForeground(NOTIFY_ID, notif, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC);
            } else {
                startForeground(NOTIFY_ID, notif);
            }
        } catch (Throwable t) {
            stopSelfClean();
            return START_NOT_STICKY;
        }

        try {
            if (wakeLock != null && !wakeLock.isHeld()) {
                wakeLock.acquire(6L * 3600L * 1000L);
            }
        } catch (Throwable ignored) {}

        if (!running) {
            running = true;
            serviceRunning = true;
            handler.removeCallbacks(tick);
            handler.post(tick);
        } else {
            updateNotification();
        }
        return START_STICKY;
    }

    private void stopSelfClean() {
        running = false;
        handler.removeCallbacks(tick);
        try {
            if (wakeLock != null && wakeLock.isHeld()) {
                wakeLock.release();
            }
        } catch (Throwable ignored) {}
        try {
            stopForeground(true);
        } catch (Throwable ignored) {}
        stopSelf();
    }

    @Override
    public void onDestroy() {
        running = false;
        handler.removeCallbacks(tick);
        try {
            if (wakeLock != null && wakeLock.isHeld()) {
                wakeLock.release();
            }
        } catch (Throwable ignored) {}
        super.onDestroy();
    }

    @Nullable
    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }

    private void sendStatus(boolean offline) {
        if (!offline && NexogramConfig.isGhostModeEnabled()) return;
        try {
            int acc = UserConfig.selectedAccount;
            if (!UserConfig.getInstance(acc).isClientActivated()) return;
            ConnectionsManager cm = ConnectionsManager.getInstance(acc);
            if (NexogramOnlineStatusPolicy.shouldWakeNetworkForKeepalive(!offline, NexogramConfig.isGhostModeEnabled())) {
                cm.resumeNetworkMaybe();
            }
            TLMethod_account_updateStatus req = new TLMethod_account_updateStatus();
            req.offline = offline;
            cm.sendRequest(req, (resp, err) -> {
                if (NexogramOnlineStatusPolicy.shouldRecordOnlineAck(err != null, offline)) {
                    lastAckMs = System.currentTimeMillis();
                    NexogramConfig.setLastOnlineTimestampSec(cm.getCurrentTime());
                    handler.post(this::updateNotification);
                }
            });
        } catch (Throwable ignored) {}
    }

    private void updateNotification() {
        try {
            NotificationManager nm = (NotificationManager) getSystemService(Context.NOTIFICATION_SERVICE);
            if (nm != null) {
                nm.notify(NOTIFY_ID, buildNotification());
            }
        } catch (Throwable ignored) {}
    }

    private Notification buildNotification() {
        ensureChannel();
        Intent open = new Intent(this, LaunchActivity.class);
        open.setFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        int piFlags = PendingIntent.FLAG_UPDATE_CURRENT | (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M ? PendingIntent.FLAG_IMMUTABLE : 0);
        PendingIntent pi = PendingIntent.getActivity(this, NOTIFY_ID, open, piFlags);

        String text = NexogramConfig.getAlwaysOnlineStatusSummary()
                + " · "
                + NexogramOnlineStatusPolicy.formatKeepaliveDeliveryStatus(lastAckMs, System.currentTimeMillis(), 60_000L);
        Notification.Builder b = Build.VERSION.SDK_INT >= Build.VERSION_CODES.O
                ? new Notification.Builder(this, CHANNEL_ID)
                : new Notification.Builder(this);
        b.setSmallIcon(android.R.drawable.presence_online)
                .setContentTitle("Nexogram: статус «В сети»")
                .setContentText(text)
                .setOngoing(true)
                .setOnlyAlertOnce(true)
                .setContentIntent(pi);
        return b.build();
    }

    private void ensureChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            NotificationManager nm = (NotificationManager) getSystemService(Context.NOTIFICATION_SERVICE);
            if (nm != null) {
                NotificationChannel ch = new NotificationChannel(CHANNEL_ID, "Режим «В сети»", NotificationManager.IMPORTANCE_LOW);
                ch.setShowBadge(false);
                nm.createNotificationChannel(ch);
            }
        }
    }
}
