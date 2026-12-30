package com.radolyn.ayugram.nexogram;

import android.graphics.Bitmap;
import android.graphics.BitmapFactory;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.FileLoader;
import org.telegram.messenger.MediaController;
import org.telegram.messenger.MessageObject;
import org.telegram.messenger.NotificationCenter;
import org.telegram.messenger.UserConfig;
import org.telegram.tgnet.TLRPC;
import org.telegram.ui.ActionBar.Theme;

import java.io.File;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Dynamic accent color from currently playing music album art (#1431).
 * Never mutates the user's saved Design Studio snapshot; reverts cleanly when paused/disabled.
 */
public final class NexogramMusicTheme {

    private static final ExecutorService EXEC = Executors.newSingleThreadExecutor();
    private static volatile int activeAccent = 0;
    private static volatile String lastKey = "";
    private static volatile boolean listenerRegistered = false;

    private NexogramMusicTheme() {}

    public static int getActiveAccent() {
        return NexogramConfig.isMusicThemeEnabled() ? activeAccent : 0;
    }

    public static void ensureRegistered() {
        if (listenerRegistered) return;
        listenerRegistered = true;
        AndroidUtilities.runOnUIThread(() -> {
            try {
                NotificationCenter.NotificationCenterDelegate delegate = (id, account, args) -> {
                    if (!NexogramConfig.isMusicThemeEnabled()) {
                        clear();
                        return;
                    }
                    if (id == NotificationCenter.messagePlayingDidReset) {
                        clear();
                    } else if (id == NotificationCenter.messagePlayingDidStart
                            || id == NotificationCenter.messagePlayingPlayStateChanged) {
                        updateFromCurrentTrack();
                    }
                };
                NotificationCenter nc = NotificationCenter.getInstance(UserConfig.selectedAccount);
                nc.addObserver(delegate, NotificationCenter.messagePlayingDidStart);
                nc.addObserver(delegate, NotificationCenter.messagePlayingDidReset);
                nc.addObserver(delegate, NotificationCenter.messagePlayingPlayStateChanged);
            } catch (Throwable ignored) {}
        });
    }

    public static void clear() {
        boolean changed = activeAccent != 0;
        activeAccent = 0;
        lastKey = "";
        if (changed) {
            AndroidUtilities.runOnUIThread(() -> {
                try {
                    Theme.refreshThemeColors(false, true);
                } catch (Throwable ignored) {}
            });
        }
    }

    public static void updateFromCurrentTrack() {
        if (!NexogramConfig.isMusicThemeEnabled()) {
            clear();
            return;
        }
        final MessageObject msg = MediaController.getInstance().getPlayingMessageObject();
        if (msg == null || !msg.isMusic() || MediaController.getInstance().isMessagePaused()) {
            clear();
            return;
        }
        final String key = msg.getDialogId() + ":" + msg.getId();
        if (key.equals(lastKey) && activeAccent != 0) return;
        lastKey = key;

        EXEC.execute(() -> {
            Bitmap bmp = loadArtworkThumb(msg);
            if (bmp == null) return;
            try {
                int w = Math.min(24, Math.max(1, bmp.getWidth()));
                int h = Math.min(24, Math.max(1, bmp.getHeight()));
                Bitmap scaled = Bitmap.createScaledBitmap(bmp, w, h, true);
                int[] pixels = new int[w * h];
                scaled.getPixels(pixels, 0, w, 0, 0, w, h);
                if (scaled != bmp) scaled.recycle();
                int extracted = NexogramMusicThemeMath.extractAccent(pixels, 0);
                if (extracted != 0 && extracted != activeAccent && NexogramConfig.isMusicThemeEnabled()) {
                    activeAccent = extracted;
                    AndroidUtilities.runOnUIThread(() -> {
                        try {
                            Theme.refreshThemeColors(false, true);
                        } catch (Throwable ignored) {}
                    });
                }
            } catch (Throwable ignored) {}
        });
    }

    private static Bitmap loadArtworkThumb(MessageObject msg) {
        try {
            TLRPC.Document doc = msg.getDocument();
            if (doc != null && doc.thumbs != null && !doc.thumbs.isEmpty()) {
                TLRPC.PhotoSize size = FileLoader.getClosestPhotoSizeWithSize(doc.thumbs, 120);
                if (size != null) {
                    File f = FileLoader.getInstance(msg.currentAccount).getPathToAttach(size, true);
                    if (f != null && f.exists()) {
                        return BitmapFactory.decodeFile(f.getAbsolutePath());
                    }
                }
            }
            if (msg.messageOwner != null && msg.messageOwner.attachPath != null) {
                File mediaFile = new File(msg.messageOwner.attachPath);
                if (mediaFile.exists()) {
                    android.media.MediaMetadataRetriever mmr = new android.media.MediaMetadataRetriever();
                    try {
                        mmr.setDataSource(mediaFile.getAbsolutePath());
                        byte[] art = mmr.getEmbeddedPicture();
                        if (art != null && art.length > 0) {
                            return BitmapFactory.decodeByteArray(art, 0, art.length);
                        }
                    } finally {
                        mmr.release();
                    }
                }
            }
        } catch (Throwable ignored) {}
        return null;
    }
}
