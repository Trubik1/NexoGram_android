package com.radolyn.ayugram.nexogram;

import static org.telegram.messenger.AndroidUtilities.dp;

import android.content.Context;
import android.media.AudioFormat;
import android.media.MediaCodec;
import android.media.MediaExtractor;
import android.media.MediaFormat;
import android.os.SystemClock;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.SeekBar;
import android.widget.TextView;
import android.widget.Toast;

import androidx.core.graphics.ColorUtils;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.FileLoader;
import org.telegram.messenger.FileLog;
import org.telegram.messenger.MediaController;
import org.telegram.messenger.MessageObject;
import org.telegram.messenger.MessageSuggestionParams;
import org.telegram.messenger.R;
import org.telegram.messenger.SendMessagesHelper;
import org.telegram.messenger.SendMessageChatArguments;
import org.telegram.messenger.SharedConfig;
import org.telegram.messenger.UserConfig;
import org.telegram.tgnet.ConnectionsManager;
import org.telegram.utils.recorder.audio.VoiceGramOpusEncoder;
import org.telegram.tgnet.TLRPC;
import org.telegram.ui.ActionBar.BottomSheet;
import org.telegram.ui.ActionBar.Theme;

import java.io.File;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * VoiceGram (#1407): converts any audio/video/round-video message into a trimmed,
 * speed-adjusted voice message in Telegram's Ogg/Opus format
 * directly from the message context menu without external bots.
 */
public final class NexogramVoiceGram {

    private static final ExecutorService CONVERSIONS = Executors.newSingleThreadExecutor();
    private static final float[] SPEEDS = {0.75f, 1.0f, 1.25f, 1.5f, 2.0f};

    private NexogramVoiceGram() {}

    public static boolean canConvert(MessageObject msg) {
        if (msg == null || msg.getDocument() == null || msg.isVoiceOnce() || msg.isRoundOnce()) return false;
        return msg.isMusic() || msg.isVideo() || msg.isRoundVideo() || msg.isVoice();
    }

    public static void show(Context ctx, int currentAccount, long dialogId, MessageObject msg,
                            MessageObject replyTo, MessageObject replyToTop, long monoForumPeer,
                            SendMessageChatArguments arguments, MessageSuggestionParams suggestion,
                            Theme.ResourcesProvider provider) {
        if (ctx == null || !canConvert(msg)) return;
        File srcFile = resolveLocalFile(currentAccount, msg);
        if (srcFile == null || !srcFile.exists()) {
            Toast.makeText(ctx, "Сначала дождитесь загрузки медиафайла", Toast.LENGTH_SHORT).show();
            return;
        }

        final int totalSec = Math.max(1, (int) Math.ceil(msg.getDuration()));
        final int[] startSec = {0};
        final int[] endSec = {Math.min(totalSec, 60)};
        final float[] speed = {1.0f};

        final boolean dark = Theme.isCurrentThemeDark();
        final int bg = Theme.getColor(Theme.key_dialogBackground, provider);
        final int cardBg = Theme.getColor(Theme.key_windowBackgroundGray, provider);
        final int textPri = Theme.getColor(Theme.key_dialogTextBlack, provider);
        final int textSec = Theme.getColor(Theme.key_dialogTextGray3, provider);
        final int accent = NexogramConfig.getDesign().color(NexogramDesign.Slot.VOICE,
                NexogramConfig.getDesign().color(NexogramDesign.Slot.ACCENT,
                        Theme.getColor(Theme.key_featuredStickers_addButton, provider)));

        final BottomSheet sheet = new BottomSheet(ctx, false, provider);
        sheet.setBackgroundColor(bg);
        sheet.fixNavigationBar(bg);

        LinearLayout root = new LinearLayout(ctx);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(18), dp(14), dp(18), dp(20));

        // Hero header
        LinearLayout header = new LinearLayout(ctx);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);
        FrameLayout badge = NexogramExpressive.animatedBadge(
                ctx, NexogramConfig.getExpressiveShape(), 42,
                ColorUtils.setAlphaComponent(accent, dark ? 48 : 30),
                R.raw.nexogram_me_voice, 24, accent);
        header.addView(badge, new LinearLayout.LayoutParams(dp(42), dp(42)));
        LinearLayout titleCol = new LinearLayout(ctx);
        titleCol.setOrientation(LinearLayout.VERTICAL);
        titleCol.setPaddingRelative(dp(12), 0, 0, 0);
        TextView title = new TextView(ctx);
        title.setText("VoiceGram • В голосовое");
        title.setTextSize(18f);
        title.setTypeface(AndroidUtilities.bold());
        title.setTextColor(textPri);
        titleCol.addView(title);
        final TextView summaryTv = new TextView(ctx);
        summaryTv.setTextSize(12.5f);
        summaryTv.setTextColor(textSec);
        titleCol.addView(summaryTv);
        header.addView(titleCol, new LinearLayout.LayoutParams(0, -2, 1f));
        root.addView(header, new LinearLayout.LayoutParams(-1, -2));

        // Trim sliders card
        LinearLayout trimCard = new LinearLayout(ctx);
        trimCard.setOrientation(LinearLayout.VERTICAL);
        trimCard.setPadding(dp(14), dp(12), dp(14), dp(12));
        NexogramM3Ui.applyLiquidGlassCard(trimCard, cardBg, ColorUtils.setAlphaComponent(accent, 34), 18);

        final TextView startTv = new TextView(ctx);
        startTv.setTextSize(13f);
        startTv.setTextColor(textPri);
        trimCard.addView(startTv);
        final SeekBar startBar = new SeekBar(ctx);
        startBar.setMax(Math.max(1, totalSec));
        trimCard.addView(startBar, new LinearLayout.LayoutParams(-1, dp(36)));

        final TextView endTv = new TextView(ctx);
        endTv.setTextSize(13f);
        endTv.setTextColor(textPri);
        trimCard.addView(endTv);
        final SeekBar endBar = new SeekBar(ctx);
        endBar.setMax(Math.max(1, totalSec));
        endBar.setProgress(endSec[0]);
        trimCard.addView(endBar, new LinearLayout.LayoutParams(-1, dp(36)));

        LinearLayout.LayoutParams tcLp = new LinearLayout.LayoutParams(-1, -2);
        tcLp.topMargin = dp(12);
        root.addView(trimCard, tcLp);

        // Speed pills
        TextView speedLbl = new TextView(ctx);
        speedLbl.setText("Скорость");
        speedLbl.setTextSize(13f);
        speedLbl.setTypeface(AndroidUtilities.bold());
        speedLbl.setTextColor(textSec);
        speedLbl.setPadding(dp(2), dp(12), 0, dp(6));
        root.addView(speedLbl);

        LinearLayout speedRow = new LinearLayout(ctx);
        speedRow.setOrientation(LinearLayout.HORIZONTAL);
        final NexogramChoiceChip[] speedChips = new NexogramChoiceChip[SPEEDS.length];

        final Runnable updateUi = () -> {
            startTv.setText("Начало: " + NexogramVoiceGramMath.formatTime(startSec[0]));
            endTv.setText("Конец: " + NexogramVoiceGramMath.formatTime(endSec[0])
                    + "  (из " + NexogramVoiceGramMath.formatTime(totalSec) + ")");
            int outDur = NexogramVoiceGramMath.outputDurationSec(startSec[0], endSec[0], speed[0]);
            summaryTv.setText("Итоговая длительность: ~" + NexogramVoiceGramMath.formatTime(outDur)
                    + " · " + speed[0] + "×");
            for (int i = 0; i < SPEEDS.length; i++) {
                speedChips[i].checked(Math.abs(SPEEDS[i] - speed[0]) < 0.01f, true);
            }
        };

        for (int i = 0; i < SPEEDS.length; i++) {
            final float sp = SPEEDS[i];
            NexogramChoiceChip chip = new NexogramChoiceChip(ctx, sp + "×", 0, false);
            chip.colors(accent, bg, textPri);
            chip.setOnClickListener(v -> {
                speed[0] = sp;
                updateUi.run();
            });
            speedChips[i] = chip;
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, -2, 1f);
            if (i > 0) lp.setMarginStart(dp(4));
            speedRow.addView(chip, lp);
        }
        android.widget.HorizontalScrollView speeds = new android.widget.HorizontalScrollView(ctx);
        speeds.setHorizontalScrollBarEnabled(false);
        speeds.setFillViewport(true);
        speeds.addView(speedRow, new FrameLayout.LayoutParams(-2, -2));
        root.addView(speeds, new LinearLayout.LayoutParams(-1, -2));

        startBar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar sb, int p, boolean fromUser) {
                if (!fromUser) return;
                startSec[0] = NexogramVoiceGramMath.clampStartSec(p, endSec[0], totalSec);
                if (sb.getProgress() != startSec[0]) sb.setProgress(startSec[0]);
                updateUi.run();
            }
            @Override public void onStartTrackingTouch(SeekBar sb) {}
            @Override public void onStopTrackingTouch(SeekBar sb) {}
        });
        endBar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar sb, int p, boolean fromUser) {
                if (!fromUser) return;
                endSec[0] = NexogramVoiceGramMath.clampEndSec(startSec[0], p, totalSec);
                if (sb.getProgress() != endSec[0]) sb.setProgress(endSec[0]);
                updateUi.run();
            }
            @Override public void onStartTrackingTouch(SeekBar sb) {}
            @Override public void onStopTrackingTouch(SeekBar sb) {}
        });
        updateUi.run();

        // Action button
        final NexogramM3Ui.WavyProgressView wavy = new NexogramM3Ui.WavyProgressView(
                ctx, accent, ColorUtils.setAlphaComponent(textSec, 50));
        wavy.setIndeterminate(true);
        wavy.setVisibility(android.view.View.GONE);
        LinearLayout.LayoutParams wLp = new LinearLayout.LayoutParams(-1, dp(16));
        wLp.topMargin = dp(10);
        root.addView(wavy, wLp);

        final TextView sendBtn = new TextView(ctx);
        sendBtn.setText("Отправить как голосовое");
        sendBtn.setTextSize(15f);
        sendBtn.setTypeface(AndroidUtilities.bold());
        int onAccent = NexogramDesign.foreground(accent);
        sendBtn.setTextColor(onAccent);
        sendBtn.setGravity(Gravity.CENTER);
        sendBtn.setMinHeight(dp(48));
        sendBtn.setPadding(dp(16), dp(12), dp(16), dp(12));
        NexogramM3Ui.attachButtonMorph(sendBtn, accent, 0, 0, 22, 12);
        LinearLayout.LayoutParams sbLp = new LinearLayout.LayoutParams(-1, -2);
        sbLp.topMargin = dp(12);
        root.addView(sendBtn, sbLp);

        final AtomicBoolean cancelled = new AtomicBoolean();
        sheet.setOnDismissListener(() -> cancelled.set(true));
        sendBtn.setOnClickListener(v -> {
            sendBtn.setEnabled(false);
            startBar.setEnabled(false);
            endBar.setEnabled(false);
            for (View chip : speedChips) chip.setEnabled(false);
            sendBtn.setText("Конвертация…");
            wavy.setVisibility(View.VISIBLE);
            final int s = startSec[0], e = endSec[0];
            final float sp = speed[0];
            final long owner = UserConfig.getInstance(currentAccount).getClientUserId();
            // The global Telegram queue also processes UI-related work and must not wait on a long decode.
            CONVERSIONS.execute(() -> {
                File destination = null;
                try {
                    if (cancelled.get()) return;
                    destination = File.createTempFile("voicegram_", ".ogg", FileLoader.getDirectory(FileLoader.MEDIA_DIR_AUDIO));
                    File output = destination;
                    TLRPC.TL_document voice = transcode(srcFile, output, s, e, sp, cancelled);
                    AndroidUtilities.runOnUIThread(() -> {
                        if (cancelled.get() || owner == 0 || UserConfig.getInstance(currentAccount).getClientUserId() != owner) {
                            discard(output);
                            return;
                        }
                        voice.id = SharedConfig.getLastLocalId();
                        voice.user_id = owner;
                        voice.date = ConnectionsManager.getInstance(currentAccount).getCurrentTime();
                        SharedConfig.saveConfig();
                        SendMessagesHelper.SendMessageParams params = SendMessagesHelper.SendMessageParams.of(
                                voice, null, output.getAbsolutePath(), dialogId, replyTo, replyToTop,
                                null, null, null, null, true, 0, 0, 0, null, null, false);
                        params.monoForumPeer = monoForumPeer;
                        params.sendMessageChatArguments = arguments;
                        params.suggestionParams = suggestion;
                        sheet.dismiss();
                        if (NexogramChatWriteLock.isChatLockedNow(dialogId)) {
                            File lockedOutput = output;
                            SendMessagesHelper.SendMessageParams lockedParams = params;
                            if (NexogramChatWriteLock.checkAndBlock(ctx, dialogId,
                                    () -> SendMessagesHelper.getInstance(currentAccount).sendMessage(lockedParams))) {
                                discard(lockedOutput);
                                return;
                            }
                        }
                        SendMessagesHelper.getInstance(currentAccount).sendMessage(params);
                    });
                } catch (Exception | LinkageError error) {
                    discard(destination);
                    if (cancelled.get()) return;
                    FileLog.e(error);
                    AndroidUtilities.runOnUIThread(() -> {
                        if (cancelled.get()) return;
                        sendBtn.setEnabled(true);
                        startBar.setEnabled(true);
                        endBar.setEnabled(true);
                        for (View chip : speedChips) chip.setEnabled(true);
                        sendBtn.setText("Отправить как голосовое");
                        wavy.setVisibility(View.GONE);
                        Toast.makeText(ctx, "Не удалось преобразовать аудио. Проверьте файл и границы фрагмента.", Toast.LENGTH_LONG).show();
                    });
                }
            });
        });

        sheet.setCustomView(root);
        sheet.show();
    }

    private static void discard(File file) {
        if (file != null && file.isFile() && !file.delete()) FileLog.e("Cannot discard incomplete VoiceGram");
    }

    private static File resolveLocalFile(int account, MessageObject msg) {
        FileLoader loader = FileLoader.getInstance(account);
        if (msg.messageOwner != null) {
            if (msg.messageOwner.attachPath != null) {
                File attached = new File(msg.messageOwner.attachPath);
                if (attached.isFile()) return attached;
            }
            File original = loader.getPathToMessage(msg.messageOwner);
            if (original != null && original.isFile()) return original;
        }
        File cached = loader.getPathToAttach(msg.getDocument(), true);
        return cached != null && cached.isFile() ? cached : null;
    }

    static TLRPC.TL_document voiceDocument(long size, double seconds, byte[] waveform) {
        TLRPC.TL_document document = new TLRPC.TL_document();
        document.file_reference = new byte[0];
        document.dc_id = Integer.MIN_VALUE;
        document.mime_type = "audio/ogg";
        document.size = size;
        TLRPC.TL_documentAttributeAudio audio = new TLRPC.TL_documentAttributeAudio();
        audio.voice = true;
        audio.flags |= 4;
        audio.waveform = waveform;
        // The TL wire representation of an audio duration is an integer number of seconds.
        audio.duration = Math.max(1L, Math.round(seconds));
        document.attributes.add(audio);
        return document;
    }

    private static TLRPC.TL_document transcode(File source, File destination, int start, int end,
                                              float speed, AtomicBoolean cancelled) throws IOException {
        MediaExtractor extractor = new MediaExtractor();
        try {
            extractor.setDataSource(source.getAbsolutePath());
            for (int i = 0; i < extractor.getTrackCount(); i++) {
                MediaFormat input = extractor.getTrackFormat(i);
                String mime = input.getString(MediaFormat.KEY_MIME);
                if (mime == null || !mime.startsWith("audio/")) continue;
                extractor.selectTrack(i);
                long startUs = start * 1_000_000L;
                long endUs = end * 1_000_000L;
                if (startUs > 0) extractor.seekTo(startUs, MediaExtractor.SEEK_TO_PREVIOUS_SYNC);
                try (VoiceGramOpusEncoder encoder = new VoiceGramOpusEncoder(destination)) {
                    NexogramVoiceGramPcm pcm = new NexogramVoiceGramPcm(speed, encoder::write);
                    MediaCodec codec = MediaCodec.createDecoderByType(mime);
                    try {
                        codec.configure(input, null, null, 0);
                        codec.start();
                        decode(extractor, codec, input, startUs, endUs, pcm, cancelled);
                    } finally {
                        codec.release();
                    }
                    byte[] waveform = pcm.finish();
                    encoder.finish();
                    if (destination.length() == 0 || MediaController.isOpusFile(destination.getAbsolutePath()) != 1) {
                        throw new IOException("Invalid Ogg/Opus stream");
                    }
                    return voiceDocument(destination.length(), pcm.durationSeconds(), waveform);
                }
            }
            throw new IOException("No audio track");
        } finally {
            extractor.release();
        }
    }

    private static void decode(MediaExtractor extractor, MediaCodec codec, MediaFormat input, long startUs, long endUs,
                               NexogramVoiceGramPcm pcm, AtomicBoolean cancelled) throws IOException {
        if (!input.containsKey(MediaFormat.KEY_SAMPLE_RATE) || !input.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) {
            throw new IOException("Audio track missing sample rate or channel count");
        }
        int rate = input.getInteger(MediaFormat.KEY_SAMPLE_RATE);
        int channels = input.getInteger(MediaFormat.KEY_CHANNEL_COUNT);
        boolean floats = false;
        MediaCodec.BufferInfo info = new MediaCodec.BufferInfo();
        boolean inputDone = false;
        long lastProgress = SystemClock.elapsedRealtime();
        while (!cancelled.get()) {
            if (SystemClock.elapsedRealtime() - lastProgress > 15_000) throw new IOException("Audio decoder stalled");
            if (!inputDone) {
                int slot = codec.dequeueInputBuffer(10_000);
                if (slot >= 0) {
                    ByteBuffer in = codec.getInputBuffer(slot);
                    if (in == null) throw new IOException("Missing codec input");
                    in.clear();
                    long pts = extractor.getSampleTime();
                    // A codec priming packet can have a negative timestamp before the first audible frame.
                    int bytes = extractor.getSampleTrackIndex() < 0 || pts >= endUs
                            ? -1 : extractor.readSampleData(in, 0);
                    if (bytes < 0) {
                        codec.queueInputBuffer(slot, 0, 0, endUs, MediaCodec.BUFFER_FLAG_END_OF_STREAM);
                        inputDone = true;
                    } else {
                        codec.queueInputBuffer(slot, 0, bytes, pts, 0);
                        extractor.advance();
                    }
                    lastProgress = SystemClock.elapsedRealtime();
                }
            }
            int slot = codec.dequeueOutputBuffer(info, 10_000);
            if (slot == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                MediaFormat fmt = codec.getOutputFormat();
                if (fmt.containsKey(MediaFormat.KEY_SAMPLE_RATE)) {
                    rate = fmt.getInteger(MediaFormat.KEY_SAMPLE_RATE);
                }
                if (fmt.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) {
                    channels = fmt.getInteger(MediaFormat.KEY_CHANNEL_COUNT);
                }
                int encoding = fmt.containsKey(MediaFormat.KEY_PCM_ENCODING)
                        ? fmt.getInteger(MediaFormat.KEY_PCM_ENCODING) : AudioFormat.ENCODING_PCM_16BIT;
                floats = encoding == AudioFormat.ENCODING_PCM_FLOAT;
                if (!floats && encoding != AudioFormat.ENCODING_PCM_16BIT) throw new IOException("Unsupported PCM encoding");
            } else if (slot >= 0) {
                try {
                    if (info.size > 0 && (info.flags & MediaCodec.BUFFER_FLAG_CODEC_CONFIG) == 0) {
                        ByteBuffer decoded = codec.getOutputBuffer(slot);
                        if (decoded == null) throw new IOException("Missing decoded audio");
                        decoded.limit(info.offset + info.size);
                        decoded.position(info.offset);
                        pcm.accept(decoded, rate, channels, floats, info.presentationTimeUs, startUs, endUs);
                    }
                } finally {
                    codec.releaseOutputBuffer(slot, false);
                }
                lastProgress = SystemClock.elapsedRealtime();
                if ((info.flags & MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) return;
            }
        }
        throw new IOException("Cancelled");
    }
}
