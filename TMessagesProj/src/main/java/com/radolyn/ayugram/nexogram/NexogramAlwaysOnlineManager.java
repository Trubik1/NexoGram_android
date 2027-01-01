package com.radolyn.ayugram.nexogram;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.ApplicationLoader;
import org.telegram.messenger.UserConfig;
import org.telegram.tgnet.ConnectionsManager;
import org.telegram.tlgen.TLMethod_account_updateStatus;

/**
 * Поддерживает статус "В сети" (постоянно или по таймеру),
 * синхронизируясь с облачным сервером и отправляя периодический keepalive TL_account.updateStatus(offline=false).
 */
public final class NexogramAlwaysOnlineManager {

    private static final long KEEPALIVE_INTERVAL_MS = 10_000L;
    private static boolean running = false;
    private static volatile long lastCloudPullMs = 0L;

    private static final Runnable TICK = new Runnable() {
        @Override
        public void run() {
            pullFromCloudIfDue();
            if (NexogramConfig.isGhostModeEnabled() || !NexogramConfig.isAlwaysOnlineActiveNow()) {
                running = false;
                NexogramOnlineService.stop(ApplicationLoader.applicationContext);
                sendStatus(true);
                NexogramConfig.notifyStatusUpdated();
                return;
            }
            if (!NexogramOnlineService.isRunning()) {
                sendStatus(false);
            }
            AndroidUtilities.runOnUIThread(this, KEEPALIVE_INTERVAL_MS);
        }
    };

    private NexogramAlwaysOnlineManager() {
    }

    public static void forceOnlineNow() {
        if (NexogramConfig.isGhostModeEnabled() || !NexogramConfig.isAlwaysOnlineActiveNow()) {
            return;
        }
        sendStatus(false);
    }

    public static synchronized void sync() {
        sync(true);
    }

    public static synchronized void sync(boolean pullCloud) {
        if (ApplicationLoader.applicationHandler == null) {
            return;
        }
        if (pullCloud) {
            pullFromCloudIfDue();
        } else {
            lastCloudPullMs = System.currentTimeMillis();
        }
        AndroidUtilities.cancelRunOnUIThread(TICK);
        if (NexogramConfig.isAlwaysOnlineActiveNow() && !NexogramConfig.isGhostModeEnabled()) {
            running = true;
            NexogramOnlineService.start(ApplicationLoader.applicationContext);
            sendStatus(false);
            AndroidUtilities.runOnUIThread(TICK, KEEPALIVE_INTERVAL_MS);
        } else {
            NexogramOnlineService.stop(ApplicationLoader.applicationContext);
            if (running) {
                running = false;
                sendStatus(true);
            }
        }
    }

    private static void pullFromCloudIfDue() {
        long now = System.currentTimeMillis();
        if (now - lastCloudPullMs < 20_000L) {
            return;
        }
        lastCloudPullMs = now;
        new Thread(() -> {
            try {
                long[] st = NexogramCloudClient.getInstance(ApplicationLoader.applicationContext).getAlwaysOnlineState();
                if (st != null) {
                    boolean enabled = st[0] == 1L;
                    long untilMs = st[1];
                    AndroidUtilities.runOnUIThread(() -> NexogramConfig.applyCloudAlwaysOnline(enabled, untilMs));
                }
            } catch (Throwable ignored) {
            }
        }, "NexogramOnlinePull").start();
    }

    private static void sendStatus(boolean offline) {
        if (!offline && NexogramConfig.isGhostModeEnabled()) {
            return;
        }
        try {
            int account = UserConfig.selectedAccount;
            if (!UserConfig.getInstance(account).isClientActivated()) {
                return;
            }
            ConnectionsManager cm = ConnectionsManager.getInstance(account);
            if (NexogramOnlineStatusPolicy.shouldWakeNetworkForKeepalive(!offline, NexogramConfig.isGhostModeEnabled())) {
                cm.resumeNetworkMaybe();
            }
            TLMethod_account_updateStatus req = new TLMethod_account_updateStatus();
            req.offline = offline;
            cm.sendRequest(req, (resp, err) -> {
                if (NexogramOnlineStatusPolicy.shouldRecordOnlineAck(err != null, offline)) {
                    NexogramConfig.setLastOnlineTimestampSec(cm.getCurrentTime());
                }
            });
        } catch (Throwable ignored) {
        }
    }
}
