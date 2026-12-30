package com.radolyn.ayugram.nexogram;

import java.util.Locale;

/**
 * Pure Java state model & resumable download logic helpers for Nexogram OTA updates.
 * Kept free of Android framework dependencies so every transition can be unit tested.
 */
public final class NexogramUpdateState {

    public enum Status {
        IDLE,
        DOWNLOADING,
        RETRYING,
        PAUSED,
        READY,
        ERROR
    }

    public static final int MAX_AUTO_RETRIES = 5;

    /**
     * Returns true only when targetUrl shares the exact scheme, host and effective port
     * as cloudUrl. Used to prevent leaking SYNC_AUTH_TOKEN to GitHub Releases or redirects.
     */
    public static boolean isSameOriginAsCloud(String targetUrl, String cloudUrl) {
        if (targetUrl == null || targetUrl.isEmpty() || cloudUrl == null || cloudUrl.isEmpty()) {
            return false;
        }
        try {
            java.net.URI target = java.net.URI.create(targetUrl.trim());
            java.net.URI cloud = java.net.URI.create(cloudUrl.trim());
            String tScheme = target.getScheme();
            String cScheme = cloud.getScheme();
            String tHost = target.getHost();
            String cHost = cloud.getHost();
            if (tScheme == null || cScheme == null || tHost == null || cHost == null) {
                return false;
            }
            int tPort = target.getPort() != -1 ? target.getPort() : ("https".equalsIgnoreCase(tScheme) ? 443 : 80);
            int cPort = cloud.getPort() != -1 ? cloud.getPort() : ("https".equalsIgnoreCase(cScheme) ? 443 : 80);
            return tScheme.equalsIgnoreCase(cScheme)
                    && tHost.equalsIgnoreCase(cHost)
                    && tPort == cPort;
        } catch (Throwable ignored) {
            return false;
        }
    }

    private Status status = Status.IDLE;
    private int versionCode = 0;
    private String versionName = "";
    private String changelog = "";
    private String downloadUrl = "";
    private long downloadedBytes = 0L;
    private long totalBytes = 0L;
    private long speedBytesPerSec = 0L;
    private int retryAttempt = 0;
    private String errorMessage = "";
    private String apkPath = "";

    public synchronized Snapshot snapshot() {
        return new Snapshot(
                status,
                versionCode,
                versionName,
                changelog,
                downloadUrl,
                downloadedBytes,
                totalBytes,
                speedBytesPerSec,
                retryAttempt,
                errorMessage,
                apkPath
        );
    }

    public synchronized void setRelease(int versionCode, String versionName, String changelog, String downloadUrl) {
        if (this.versionCode != versionCode) {
            this.versionCode = versionCode;
            this.downloadedBytes = 0L;
            this.totalBytes = 0L;
            this.speedBytesPerSec = 0L;
            this.retryAttempt = 0;
            this.errorMessage = "";
            this.apkPath = "";
            this.status = Status.IDLE;
        }
        this.versionName = versionName == null ? "" : versionName;
        this.changelog = changelog == null ? "" : changelog;
        this.downloadUrl = downloadUrl == null ? "" : downloadUrl;
    }

    public synchronized void markDownloading(long downloadedBytes, long totalBytes) {
        this.status = Status.DOWNLOADING;
        this.downloadedBytes = Math.max(0L, downloadedBytes);
        if (totalBytes > 0L) {
            this.totalBytes = totalBytes;
        }
        this.errorMessage = "";
    }

    public synchronized void updateProgress(long downloadedBytes, long totalBytes, long speedBytesPerSec) {
        this.downloadedBytes = Math.max(0L, downloadedBytes);
        if (totalBytes > 0L) {
            this.totalBytes = totalBytes;
        }
        this.speedBytesPerSec = Math.max(0L, speedBytesPerSec);
    }

    public synchronized void markRetrying(int attempt, String reason) {
        this.status = Status.RETRYING;
        this.retryAttempt = Math.max(1, attempt);
        this.speedBytesPerSec = 0L;
        this.errorMessage = reason == null ? "" : reason;
    }

    public synchronized void markPaused() {
        this.status = Status.PAUSED;
        this.speedBytesPerSec = 0L;
        this.errorMessage = "";
    }

    public synchronized void restorePartial(long partialBytes, long knownTotalBytes) {
        if (partialBytes > 0L && status == Status.IDLE) {
            this.status = Status.PAUSED;
            this.downloadedBytes = partialBytes;
            if (knownTotalBytes > 0L) {
                this.totalBytes = knownTotalBytes;
            }
        }
    }

    public synchronized void markReady(String apkPath, long sizeBytes) {
        this.status = Status.READY;
        this.apkPath = apkPath == null ? "" : apkPath;
        if (sizeBytes > 0L) {
            this.totalBytes = sizeBytes;
            this.downloadedBytes = sizeBytes;
        }
        this.speedBytesPerSec = 0L;
        this.retryAttempt = 0;
        this.errorMessage = "";
    }

    public synchronized void markError(String message) {
        this.status = Status.ERROR;
        this.speedBytesPerSec = 0L;
        this.errorMessage = message == null ? "Ошибка сети" : message;
    }

    public synchronized void resetToIdle() {
        this.status = Status.IDLE;
        this.downloadedBytes = 0L;
        this.speedBytesPerSec = 0L;
        this.retryAttempt = 0;
        this.errorMessage = "";
        this.apkPath = "";
    }

    /** Returns an HTTP Range header value to resume from existing partial bytes, or null for fresh download. */
    public static String buildRangeHeader(long existingBytes) {
        return existingBytes > 0L ? "bytes=" + existingBytes + "-" : null;
    }

    /** Computes retry delay in milliseconds (1s, 2s, 4s, 6s, 8s). */
    public static long retryBackoffMs(int attempt) {
        switch (attempt) {
            case 1: return 1000L;
            case 2: return 2000L;
            case 3: return 4000L;
            case 4: return 6000L;
            default: return 8000L;
        }
    }

    /**
     * Parses `Content-Range: bytes start-end/total` and returns total length if valid, otherwise -1.
     */
    public static long parseContentRangeTotal(String contentRange) {
        if (contentRange == null) return -1L;
        int slash = contentRange.lastIndexOf('/');
        if (slash < 0 || slash + 1 >= contentRange.length()) return -1L;
        String totalStr = contentRange.substring(slash + 1).trim();
        if ("*".equals(totalStr)) return -1L;
        try {
            long total = Long.parseLong(totalStr);
            return total > 0L ? total : -1L;
        } catch (NumberFormatException ignored) {
            return -1L;
        }
    }

    /** Computes whether a partial file should be appended (206) or restarted (200). */
    public static long resolveStartOffset(int httpCode, long existingBytes) {
        if (httpCode == 206 && existingBytes > 0L) {
            return existingBytes;
        }
        return 0L;
    }

    /** Returns 0..100 integer percentage, or 0 if total is unknown. */
    public static int computePercent(long downloadedBytes, long totalBytes) {
        if (totalBytes <= 0L || downloadedBytes <= 0L) return 0;
        if (downloadedBytes >= totalBytes) return 100;
        return (int) Math.min(100L, (downloadedBytes * 100L) / totalBytes);
    }

    public static String formatMegabytes(long bytes) {
        double mb = Math.max(0L, bytes) / (1024.0 * 1024.0);
        return String.format(Locale.US, "%.1f МБ", mb);
    }

    public static final class Snapshot {
        public final Status status;
        public final int versionCode;
        public final String versionName;
        public final String changelog;
        public final String downloadUrl;
        public final long downloadedBytes;
        public final long totalBytes;
        public final long speedBytesPerSec;
        public final int retryAttempt;
        public final String errorMessage;
        public final String apkPath;

        Snapshot(Status status, int versionCode, String versionName, String changelog, String downloadUrl,
                 long downloadedBytes, long totalBytes, long speedBytesPerSec, int retryAttempt,
                 String errorMessage, String apkPath) {
            this.status = status;
            this.versionCode = versionCode;
            this.versionName = versionName;
            this.changelog = changelog;
            this.downloadUrl = downloadUrl;
            this.downloadedBytes = downloadedBytes;
            this.totalBytes = totalBytes;
            this.speedBytesPerSec = speedBytesPerSec;
            this.retryAttempt = retryAttempt;
            this.errorMessage = errorMessage;
            this.apkPath = apkPath;
        }

        public int percent() {
            return computePercent(downloadedBytes, totalBytes);
        }

        public boolean isActiveOrSaved() {
            return status == Status.DOWNLOADING
                    || status == Status.RETRYING
                    || status == Status.PAUSED
                    || status == Status.READY
                    || status == Status.ERROR;
        }

        public String statusLine() {
            switch (status) {
                case DOWNLOADING: {
                    String base = totalBytes > 0L
                            ? formatMegabytes(downloadedBytes) + " / " + formatMegabytes(totalBytes) + " (" + percent() + "%)"
                            : formatMegabytes(downloadedBytes);
                    if (speedBytesPerSec > 0L) {
                        return base + "  •  " + formatMegabytes(speedBytesPerSec) + "/с";
                    }
                    return base;
                }
                case RETRYING:
                    return "Связь прервалась — повтор " + retryAttempt + "/" + MAX_AUTO_RETRIES
                            + " (" + percent() + "%)";
                case PAUSED:
                    return totalBytes > 0L
                            ? "Пауза — " + formatMegabytes(downloadedBytes) + " / " + formatMegabytes(totalBytes) + " (" + percent() + "%)"
                            : "Пауза — " + formatMegabytes(downloadedBytes);
                case READY:
                    return totalBytes > 0L
                            ? "Скачано " + formatMegabytes(totalBytes) + " — готово к установке"
                            : "Готово к установке";
                case ERROR:
                    return (errorMessage.isEmpty() ? "Ошибка загрузки" : errorMessage)
                            + (downloadedBytes > 0L ? " (" + percent() + "% сохранено)" : "");
                case IDLE:
                default:
                    return "Загрузка идёт в фоне с поддержкой паузы и докачки.";
            }
        }
    }
}
