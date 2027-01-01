package com.radolyn.ayugram.nexogram;

import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.media.MediaMetadataRetriever;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.FileLoader;
import org.telegram.messenger.FileLog;
import org.telegram.messenger.ImageLoader;
import org.telegram.messenger.ImageLocation;
import org.telegram.messenger.MediaController;
import org.telegram.messenger.MessageObject;
import org.telegram.messenger.NotificationCenter;
import org.telegram.messenger.UserConfig;
import org.telegram.tgnet.TLRPC;
import org.telegram.ui.ActionBar.Theme;

import java.io.File;
import java.io.IOException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicReference;

/** Playback and observers live on the UI thread. Only file access and bitmap work run on the worker. */
public final class NexogramMusicTheme {
    private static final ExecutorService ARTWORK = Executors.newSingleThreadExecutor();
    private static final NotificationCenter.NotificationCenterDelegate PLAYER =
            (id, account, args) -> updateFromCurrentTrack();
    private static boolean listening;
    private static volatile Track current;
    private static final AtomicReference<Overlay> OVERLAY = new AtomicReference<>();

    private NexogramMusicTheme() {}

    /** Called after launch and after either preference changes. */
    public static void refresh() {
        boolean enabled = NexogramConfig.isMusicThemeEnabled();
        if (enabled != listening) {
            listening = enabled;
            for (int account = 0; account < UserConfig.MAX_ACCOUNT_COUNT; account++) {
                NotificationCenter center = NotificationCenter.getInstance(account);
                if (enabled) {
                    center.addObserver(PLAYER, NotificationCenter.messagePlayingDidStart);
                    center.addObserver(PLAYER, NotificationCenter.messagePlayingDidReset);
                    center.addObserver(PLAYER, NotificationCenter.messagePlayingPlayStateChanged);
                } else {
                    center.removeObserver(PLAYER, NotificationCenter.messagePlayingDidStart);
                    center.removeObserver(PLAYER, NotificationCenter.messagePlayingDidReset);
                    center.removeObserver(PLAYER, NotificationCenter.messagePlayingPlayStateChanged);
                }
            }
        }
        updateFromCurrentTrack();
        Overlay active = OVERLAY.get();
        if (active != null) publish(active.color);
    }

    private static MessageObject playing() {
        if (!listening) return null;
        MediaController player = MediaController.getInstance();
        MessageObject msg = player.getPlayingMessageObject();
        return msg != null && msg.isMusic() && !player.isMessagePaused() ? msg : null;
    }

    private static void updateFromCurrentTrack() {
        MessageObject msg = playing();
        if (current != null) {
            if (current.matches(msg)) return;
            current.cancel();
            current = null;
        }
        publish(0);
        if (msg == null) return;
        current = new Track(msg);
        current.decode(null);
    }

    private static void publish(int color) {
        Overlay previous = OVERLAY.get();
        boolean override = color != 0 && NexogramConfig.isMusicThemeOverrideEnabled();
        if (previous == null ? color == 0 : previous.color == color && previous.override == override) return;
        OVERLAY.set(color == 0 ? null : new Overlay(color, override, NexogramConfig.getDesign()));
        Theme.refreshThemeColors(false, true);
    }

    // Theme.getColor is called for every drawing pass. Do not query preferences or clone a design per key.
    static NexogramDesign forDisplay(NexogramDesign saved) {
        Overlay active = OVERLAY.get();
        if (active == null) return saved;
        if (active.saved == saved) return active.display;
        Overlay updated = new Overlay(active.color, active.override, saved);
        OVERLAY.compareAndSet(active, updated);
        return updated.display;
    }

    private static final class Overlay {
        final int color;
        final boolean override;
        final NexogramDesign saved, display;

        Overlay(int color, boolean override, NexogramDesign saved) {
            this.color = color;
            this.override = override;
            this.saved = saved;
            this.display = NexogramMusicThemeMath.forPlayback(saved, color, override);
        }
    }

    private static final class Track implements NotificationCenter.NotificationCenterDelegate {
        final MessageObject msg;
        final TLRPC.Document document;
        final TLRPC.PhotoSize thumb;
        final ImageLocation location;
        final NexogramCoverRequest request;
        private boolean observing;

        Track(MessageObject msg) {
            this.msg = msg;
            document = msg.getDocument();
            thumb = document == null ? null :
                    FileLoader.getClosestPhotoSizeWithSize(document.thumbs, 120, false, null, true);
            location = thumb == null || thumb.location == null || thumb.location instanceof TLRPC.TL_fileLocationUnavailable
                    ? null : ImageLocation.getForDocument(thumb, document);
            String name = location == null || location.location == null ? null
                    : FileLoader.getAttachFileName(location.location, null);
            if (name != null && name.contains(String.valueOf(Integer.MIN_VALUE))) name = null;
            request = new NexogramCoverRequest(msg.currentAccount, name);
        }

        boolean matches(MessageObject other) {
            if (other == null || other.currentAccount != request.account || msg.getDialogId() != other.getDialogId()
                    || msg.getId() != other.getId()) return false;
            TLRPC.Document next = other.getDocument();
            return next == document || (next != null && document != null && next.id != 0 && next.id == document.id);
        }

        void cancel() {
            request.cancel();
            unobserve();
        }

        private void unobserve() {
            if (!observing) return;
            observing = false;
            NotificationCenter center = NotificationCenter.getInstance(request.account);
            center.removeObserver(this, NotificationCenter.fileLoaded);
            center.removeObserver(this, NotificationCenter.fileLoadFailed);
        }

        private void download() {
            NotificationCenter center = NotificationCenter.getInstance(request.account);
            observing = true;
            center.addObserver(this, NotificationCenter.fileLoaded);
            center.addObserver(this, NotificationCenter.fileLoadFailed);
            try {
                // Use the same extension and cache type as getPathToAttach(thumb, true).
                FileLoader.getInstance(request.account).loadFile(location, msg, null, FileLoader.PRIORITY_NORMAL, 1);
            } catch (RuntimeException error) {
                FileLog.e(error);
                onDownload(request.account, request.fileName, false, null);
            }
        }

        @Override public void didReceivedNotification(int id, int account, Object... args) {
            if (args.length == 0 || !(args[0] instanceof String fileName)) return;
            File file = args.length > 1 && args[1] instanceof File f ? f : null;
            onDownload(account, fileName, id == NotificationCenter.fileLoaded, file);
        }

        private void onDownload(int account, String name, boolean loaded, File file) {
            if (current != this || !request.onFile(account, name, loaded)) return;
            unobserve();
            decode(loaded ? file : null);
        }

        private void decode(File downloaded) {
            NexogramCoverRequest.Step step = request.step();
            ARTWORK.execute(() -> {
                if (current != this) return;
                int accent = 0;
                try {
                    Bitmap art = step == NexogramCoverRequest.Step.EMBEDDED
                            ? embedded() : thumbnail(downloaded, step == NexogramCoverRequest.Step.CHECK_CACHE);
                    if (art != null) accent = sample(art);
                } catch (IOException | RuntimeException error) {
                    FileLog.e(error);
                }
                int color = accent;
                AndroidUtilities.runOnUIThread(() -> decoded(color));
            });
        }

        private void decoded(int color) {
            if (current != this) return;
            if (!matches(playing())) {
                updateFromCurrentTrack();
                return;
            }
            if (request.decoded(color)) {
                publish(color);
            } else if (request.step() == NexogramCoverRequest.Step.DOWNLOAD) {
                download();
            } else if (request.step() == NexogramCoverRequest.Step.EMBEDDED) {
                decode(null);
            }
        }

        private Bitmap thumbnail(File downloaded, boolean allowInline) {
            if (thumb == null) return null;
            if (allowInline && thumb.bytes != null && thumb.bytes.length > 0) {
                Bitmap inline = decodeScaled(null, thumb.bytes);
                if (inline != null) return inline;
            }
            if (downloaded != null && downloaded.isFile()) return decodeScaled(downloaded, null);
            if (request.fileName.isEmpty()) return null;
            FileLoader loader = FileLoader.getInstance(request.account);
            File file = loader.getPathToAttach(thumb, true);
            if (file == null || !file.isFile()) file = loader.getPathToAttach(thumb, false);
            return file != null && file.isFile() ? decodeScaled(file, null) : null;
        }

        private Bitmap embedded() throws IOException {
            if (document != null) {
                TLRPC.TL_photoStrippedSize stripped = FileLoader.getStrippedPhotoSize(document.thumbs);
                if (stripped != null && stripped.bytes != null) {
                    Bitmap tiny = ImageLoader.getStrippedPhotoBitmap(stripped.bytes, null);
                    // The 1x1 error fallback belongs to ImageLoader and must never be recycled here.
                    if (tiny != null && (tiny.getWidth() > 1 || tiny.getHeight() > 1)) return tiny;
                }
            }
            if (msg.messageOwner == null) return null;
            String attached = msg.messageOwner.attachPath;
            File media = attached == null ? null : new File(attached);
            if (media == null || !media.isFile()) {
                media = FileLoader.getInstance(request.account).getPathToMessage(msg.messageOwner);
            }
            if (media == null || !media.isFile()) return null;
            MediaMetadataRetriever metadata = new MediaMetadataRetriever();
            try {
                metadata.setDataSource(media.getAbsolutePath());
                byte[] artwork = metadata.getEmbeddedPicture();
                return artwork == null || artwork.length == 0 ? null : decodeScaled(null, artwork);
            } finally {
                metadata.release();
            }
        }
    }

    /** Embedded pictures may be full-size album covers. Decode only a small sample. */
    private static Bitmap decodeScaled(File file, byte[] bytes) {
        BitmapFactory.Options options = new BitmapFactory.Options();
        options.inJustDecodeBounds = true;
        if (file != null) BitmapFactory.decodeFile(file.getPath(), options);
        else BitmapFactory.decodeByteArray(bytes, 0, bytes.length, options);
        if (options.outWidth < 1 || options.outHeight < 1) return null;
        options.inJustDecodeBounds = false;
        int side = Math.max(options.outWidth, options.outHeight);
        options.inSampleSize = 1;
        while (side / options.inSampleSize > 128) options.inSampleSize *= 2;
        return file != null ? BitmapFactory.decodeFile(file.getPath(), options)
                : BitmapFactory.decodeByteArray(bytes, 0, bytes.length, options);
    }

    private static int sample(Bitmap art) {
        Bitmap scaled = null;
        try {
            int w = Math.min(24, art.getWidth()), h = Math.min(24, art.getHeight());
            scaled = Bitmap.createScaledBitmap(art, w, h, true);
            int[] pixels = new int[w * h];
            scaled.getPixels(pixels, 0, w, 0, 0, w, h);
            return NexogramMusicThemeMath.extractAccent(pixels, 0);
        } finally {
            if (scaled != null && scaled != art) scaled.recycle();
            art.recycle();
        }
    }
}
