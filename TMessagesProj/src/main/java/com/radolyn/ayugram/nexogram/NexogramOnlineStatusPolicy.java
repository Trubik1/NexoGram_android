package com.radolyn.ayugram.nexogram;

/**
 * Pure policy rules for own profile status, Ghost Mode, and online status packet sync.
 * Covered by pure JVM unit tests in NexogramOnlineAndStatsTest.
 */
public final class NexogramOnlineStatusPolicy {

    private NexogramOnlineStatusPolicy() {
    }

    /**
     * Decides whether the user's OWN profile should display "Online" vs real last-seen time.
     */
    public static boolean shouldShowSelfOnline(
            boolean ghostModeEnabled,
            boolean sendOnlinePackets,
            boolean alwaysOnlineActiveNow,
            int statusExpiresSec,
            int currentTimeSec
    ) {
        if (ghostModeEnabled || !sendOnlinePackets) {
            return false;
        }
        if (alwaysOnlineActiveNow) {
            return true;
        }
        return statusExpiresSec > currentTimeSec;
    }

    /**
     * Computes the `offline` field to send in TL_account.updateStatus.
     */
    public static boolean computeTargetOfflineFlag(
            boolean ghostModeEnabled,
            boolean sendOnlinePackets,
            boolean alwaysOnlineActiveNow
    ) {
        if (ghostModeEnabled) {
            return true;
        }
        if (alwaysOnlineActiveNow) {
            return false;
        }
        return !sendOnlinePackets;
    }

    /**
     * Tracks whether the last successfully sent updateStatus request marked the user offline.
     */
    public static boolean nextOfflineSentAfterSuccess(boolean requestOffline) {
        return requestOffline;
    }

    public static String formatOnlineSummary(
            boolean ghostModeEnabled,
            boolean sendOnlinePackets,
            boolean alwaysOnlineActiveNow
    ) {
        if (ghostModeEnabled) {
            return "Режим призрака";
        }
        if (alwaysOnlineActiveNow) {
            return "Вечный онлайн";
        }
        if (!sendOnlinePackets) {
            return "Скрытый онлайн";
        }
        return "Обычный статус";
    }

    public static boolean shouldSendStatusUpdate(
            long lastSentMs,
            long nowMs,
            boolean targetOffline,
            boolean lastSentOffline,
            long minIntervalMs
    ) {
        if (lastSentMs <= 0L || targetOffline != lastSentOffline) {
            return true;
        }
        return (nowMs - lastSentMs) >= Math.max(0L, minIntervalMs);
    }

    public static boolean shouldWakeNetworkForKeepalive(boolean alwaysOnlineActive, boolean ghostModeEnabled) {
        return alwaysOnlineActive && !ghostModeEnabled;
    }

    public static boolean shouldRecordOnlineAck(boolean hasError, boolean requestOffline) {
        return !hasError && !requestOffline;
    }

    public static String formatKeepaliveDeliveryStatus(long lastAckMs, long nowMs, long staleThresholdMs) {
        if (lastAckMs <= 0L) {
            return "подключение...";
        }
        if ((nowMs - lastAckMs) > Math.max(0L, staleThresholdMs)) {
            return "ожидание сети";
        }
        return "подтверждено";
    }

    public static boolean shouldSendReadForDialog(boolean globalSendRead, boolean chatGhostEnabled) {
        return globalSendRead && !chatGhostEnabled;
    }

    public static boolean shouldSendTypingForDialog(boolean globalSendTyping, boolean chatGhostEnabled) {
        return globalSendTyping && !chatGhostEnabled;
    }

    /**
     * When Ghost Mode (or hidden online) is active and Telegram tries to send offline=false,
     * drop the request silently instead of rewriting it to offline=true — rewriting refreshes
     * Telegram's server-side last_seen timestamp to "just now / seconds ago".
     */
    public static boolean shouldDropOnlinePacket(
            boolean ghostModeEnabled,
            boolean sendOnlinePackets,
            boolean alwaysOnlineActiveNow,
            boolean requestOffline
    ) {
        if (requestOffline || alwaysOnlineActiveNow) {
            return false;
        }
        return ghostModeEnabled || !sendOnlinePackets;
    }
}
