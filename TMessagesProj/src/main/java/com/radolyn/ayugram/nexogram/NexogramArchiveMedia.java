package com.radolyn.ayugram.nexogram;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.media.AudioAttributes;
import android.media.MediaDataSource;
import android.media.MediaPlayer;
import android.view.Gravity;
import android.view.SurfaceHolder;
import android.view.SurfaceView;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.SeekBar;
import android.widget.Toast;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.R;
import org.telegram.ui.ActionBar.AlertDialog;
import org.telegram.ui.ActionBar.BaseFragment;

import java.io.IOException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import static android.view.ViewGroup.LayoutParams.MATCH_PARENT;
import static android.view.ViewGroup.LayoutParams.WRAP_CONTENT;
import static org.telegram.messenger.AndroidUtilities.dp;
import static org.telegram.messenger.LocaleController.getString;

/** On-demand previews. Neither the bearer token nor an archive file is handed to another app. */
final class NexogramArchiveMedia {
    private NexogramArchiveMedia() {}
    private static final ExecutorService LOADER = Executors.newSingleThreadExecutor(
            r -> new Thread(r, "NexogramArchiveMedia"));

    static void open(BaseFragment parent, long owner, NexogramArchiveDb.Entry row) {
        Context context = parent.getParentActivity();
        int account = parent.getCurrentAccount();
        if (context == null || !NexogramArchiveClient.active(account, owner)) return;
        AlertDialog loading = new AlertDialog.Builder(context, parent.getResourceProvider())
                .setMessage(getString(R.string.NexogramArchiveFetching))
                .setNegativeButton(getString(R.string.Cancel), null).create();
        parent.showDialog(loading);
        LOADER.execute(() -> {
            try {
                byte[] data = NexogramArchiveClient.loadMedia(account, owner, row);
                if (data.length == 0) throw new IOException();
                Bitmap image = NexogramArchiveAttachment.image(row.media) ? decode(data) : null;
                AndroidUtilities.runOnUIThread(() -> {
                    if (!loading.isShowing()) return;
                    loading.dismiss();
                    if (!NexogramArchiveClient.active(account, owner) || parent.getParentActivity() == null) return;
                    if (image != null) {
                        ImageView preview = new ImageView(context);
                        preview.setImageBitmap(image);
                        preview.setAdjustViewBounds(true);
                        preview.setScaleType(ImageView.ScaleType.FIT_CENTER);
                        preview.setMaxHeight(Math.max(dp(120), AndroidUtilities.displaySize.y / 2));
                        preview.setContentDescription(NexogramDeletedMessages.mediaLabel(row.media));
                        parent.showDialog(new AlertDialog.Builder(context, parent.getResourceProvider())
                                .setView(preview).setNegativeButton(getString(R.string.Close), null).create());
                    } else {
                        try {
                            new Player(parent, data, row.media, owner).show();
                        } catch (RuntimeException e) {
                            failure(context);
                        }
                    }
                });
            } catch (IOException | RuntimeException e) {
                AndroidUtilities.runOnUIThread(() -> {
                    if (!loading.isShowing()) return;
                    loading.dismiss();
                    if (NexogramArchiveClient.active(account, owner)) failure(context);
                });
            }
        });
    }

    private static Bitmap decode(byte[] data) throws IOException {
        BitmapFactory.Options options = new BitmapFactory.Options();
        options.inJustDecodeBounds = true;
        BitmapFactory.decodeByteArray(data, 0, data.length, options);
        options.inSampleSize = NexogramArchiveAttachment.sampleSize(options.outWidth, options.outHeight);
        if (options.inSampleSize == 0) throw new IOException();
        options.inJustDecodeBounds = false;
        Bitmap result = BitmapFactory.decodeByteArray(data, 0, data.length, options);
        if (result == null) throw new IOException();
        return result;
    }

    private static void failure(Context context) {
        Toast.makeText(context, getString(R.string.NexogramArchiveNoMedia), Toast.LENGTH_SHORT).show();
    }

    private static final class Player implements SurfaceHolder.Callback {
        final BaseFragment parent;
        final MediaPlayer player = new MediaPlayer();
        final Context context;
        final byte[] data;
        final String kind;
        final long owner;
        final SeekBar position;
        final NexogramChoiceChip toggle;
        final Runnable update = this::progress;
        AlertDialog dialog;
        SurfaceHolder screen;
        boolean ready, released;

        Player(BaseFragment parent, byte[] data, String kind, long owner) {
            this.parent = parent;
            this.context = parent.getParentActivity();
            this.data = data;
            this.kind = kind;
            this.owner = owner;
            position = new SeekBar(context);
            toggle = new NexogramChoiceChip(context, getString(R.string.NexogramArchivePlay), 0, false);
        }

        void show() {
            LinearLayout content = new LinearLayout(context);
            content.setOrientation(LinearLayout.VERTICAL);
            content.setPadding(dp(16), 0, dp(16), 0);
            FrameLayout frame = new FrameLayout(context);
            if (NexogramArchiveAttachment.video(kind)) {
                SurfaceView video = new SurfaceView(context);
                video.getHolder().addCallback(this);
                video.setZOrderMediaOverlay(true);
                frame.addView(video, new FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT, Gravity.CENTER));
                content.addView(frame, MATCH_PARENT, Math.min(dp(280), AndroidUtilities.displaySize.y / 3));
                player.setOnVideoSizeChangedListener((mp, w, h) -> frame.post(() -> {
                    if (released || w <= 0 || h <= 0 || frame.getWidth() == 0 || frame.getHeight() == 0) return;
                    float scale = Math.min(frame.getWidth() / (float) w, frame.getHeight() / (float) h);
                    video.setLayoutParams(new FrameLayout.LayoutParams(Math.max(1, (int) (w * scale)),
                            Math.max(1, (int) (h * scale)), Gravity.CENTER));
                }));
            }
            position.setEnabled(false);
            position.setContentDescription(NexogramDeletedMessages.mediaLabel(kind));
            position.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
                @Override public void onProgressChanged(SeekBar bar, int value, boolean fromUser) {
                    if (fromUser && ready && !released) player.seekTo(value);
                }
                @Override public void onStartTrackingTouch(SeekBar bar) {}
                @Override public void onStopTrackingTouch(SeekBar bar) {}
            });
            content.addView(position, MATCH_PARENT, dp(48));
            toggle.setEnabled(false);
            toggle.setOnClickListener(v -> {
                if (!ready || released) return;
                if (player.isPlaying()) player.pause();
                else if (NexogramArchiveClient.active(parent.getCurrentAccount(), owner)) player.start();
                progress();
            });
            content.addView(toggle, MATCH_PARENT, WRAP_CONTENT);
            dialog = new AlertDialog.Builder(context, parent.getResourceProvider())
                    .setTitle(NexogramDeletedMessages.mediaLabel(kind)).setView(content)
                    .setNegativeButton(getString(R.string.Close), null).create();
            // The fragment owns the dialog dismiss listener. Release even on navigation or screen lock.
            content.addOnAttachStateChangeListener(new android.view.View.OnAttachStateChangeListener() {
                @Override public void onViewAttachedToWindow(android.view.View v) {}
                @Override public void onViewDetachedFromWindow(android.view.View v) { release(); }
            });
            parent.showDialog(dialog);
            if (!dialog.isShowing()) { release(); return; }
            try {
                player.setAudioAttributes(new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).build());
                player.setDataSource(new MediaDataSource() {
                    @Override public int readAt(long pos, byte[] out, int start, int count) {
                        return NexogramArchiveAttachment.readAt(data, pos, out, start, count);
                    }
                    @Override public long getSize() { return data.length; }
                    @Override public void close() {}
                });
                player.setOnPreparedListener(mp -> {
                    if (released) return;
                    position.setMax(Math.max(1, mp.getDuration()));
                    ready = true;
                    position.setEnabled(true);
                    toggle.setEnabled(true);
                    if (screen != null) mp.setDisplay(screen);
                });
                player.setOnErrorListener((mp, what, extra) -> {
                    if (!released) { release(); dialog.dismiss(); failure(context); }
                    return true;
                });
                player.setOnCompletionListener(mp -> {
                    if (!released) { mp.seekTo(0); progress(); }
                });
                player.prepareAsync();
            } catch (RuntimeException e) {
                release();
                dialog.dismiss();
                failure(context);
            }
        }

        private void progress() {
            toggle.removeCallbacks(update);
            if (released || !ready) return;
            if (!NexogramArchiveClient.active(parent.getCurrentAccount(), owner)) {
                release();
                dialog.dismiss();
                return;
            }
            boolean playing = player.isPlaying();
            toggle.setText(getString(playing ? R.string.NexogramArchivePause : R.string.NexogramArchivePlay));
            toggle.checked(playing, false);
            if (!position.isPressed()) position.setProgress(player.getCurrentPosition());
            if (playing) toggle.postDelayed(update, 350);
        }

        private void release() {
            if (released) return;
            released = true;
            toggle.removeCallbacks(update);
            player.release();
        }

        @Override public void surfaceCreated(SurfaceHolder holder) {
            screen = holder;
            if (ready && !released) player.setDisplay(holder);
        }

        @Override public void surfaceDestroyed(SurfaceHolder holder) {
            screen = null;
            if (!released && ready) player.setDisplay(null);
        }

        @Override public void surfaceChanged(SurfaceHolder holder, int format, int width, int height) {}
    }
}
