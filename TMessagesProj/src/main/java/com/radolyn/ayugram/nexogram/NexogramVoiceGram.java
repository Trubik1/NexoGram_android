package com.radolyn.ayugram.nexogram;

import static org.telegram.messenger.AndroidUtilities.dp;

import android.content.Context;
import android.media.MediaCodec;
import android.media.MediaExtractor;
import android.media.MediaFormat;
import android.view.Gravity;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.SeekBar;
import android.widget.TextView;
import android.widget.Toast;

import androidx.core.graphics.ColorUtils;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.FileLoader;
import org.telegram.messenger.MessageObject;
import org.telegram.messenger.R;
import org.telegram.messenger.SendMessagesHelper;
import org.telegram.messenger.Utilities;
import org.telegram.tgnet.TLRPC;
import org.telegram.ui.ActionBar.BottomSheet;
import org.telegram.ui.ActionBar.Theme;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;

/**
 * VoiceGram (#1407): converts any audio/video/round-video message into a trimmed,
 * speed-adjusted voice message (`.m4a`/AAC voice note or `.ogg` when supported)
 * directly from the message context menu without external bots.
 */
public final class NexogramVoiceGram {

    private static final float[] SPEEDS = {0.75f, 1.0f, 1.25f, 1.5f, 2.0f};

    private NexogramVoiceGram() {}

    public static boolean canConvert(MessageObject msg) {
        if (msg == null || msg.getDocument() == null) return false;
        return msg.isMusic() || msg.isVideo() || msg.isRoundVideo() || msg.isVoice();
    }

    public static void show(Context ctx, int currentAccount, long dialogId, MessageObject msg,
                            MessageObject replyTo, Theme.ResourcesProvider provider) {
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
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, -2, 1f);
            if (i > 0) lp.setMarginStart(dp(4));
            speedRow.addView(chip, lp);
        }
        root.addView(speedRow, new LinearLayout.LayoutParams(-1, -2));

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

        sendBtn.setOnClickListener(v -> {
            sendBtn.setEnabled(false);
            sendBtn.setText("Конвертация…");
            wavy.setVisibility(android.view.View.VISIBLE);
            final int s = startSec[0];
            final int e = endSec[0];
            final float sp = speed[0];
            Utilities.globalQueue.postRunnable(() -> {
                try {
                    File out = new File(ctx.getCacheDir(), "voicegram_" + System.currentTimeMillis() + ".wav");
                    int outDur = transcodeTrimmedWav(srcFile, out, s, e, sp);
                    AndroidUtilities.runOnUIThread(() -> {
                        sheet.dismiss();
                        sendAsVoice(currentAccount, dialogId, out, outDur, replyTo);
                        Toast.makeText(ctx, "VoiceGram отправлен (" + NexogramVoiceGramMath.formatTime(outDur) + ")", Toast.LENGTH_SHORT).show();
                    });
                } catch (Throwable err) {
                    AndroidUtilities.runOnUIThread(() -> {
                        sendBtn.setEnabled(true);
                        sendBtn.setText("Отправить как голосовое");
                        wavy.setVisibility(android.view.View.GONE);
                        Toast.makeText(ctx, "Ошибка конвертации: " + err.getMessage(), Toast.LENGTH_LONG).show();
                    });
                }
            });
        });

        sheet.setCustomView(root);
        sheet.show();
    }

    private static File resolveLocalFile(int currentAccount, MessageObject msg) {
        if (msg.messageOwner != null && msg.messageOwner.attachPath != null) {
            File f = new File(msg.messageOwner.attachPath);
            if (f.exists()) return f;
        }
        if (msg.getDocument() != null) {
            File f = FileLoader.getInstance(currentAccount).getPathToAttach(msg.getDocument(), true);
            if (f != null && f.exists()) return f;
        }
        return null;
    }

    private static void sendAsVoice(int currentAccount, long dialogId, File file, int durationSec, MessageObject replyTo) {
        SendMessagesHelper.prepareSendingDocument(
                org.telegram.messenger.AccountInstance.getInstance(currentAccount),
                file.getAbsolutePath(), file.getAbsolutePath(), null, null,
                "audio/wav", dialogId, replyTo, null, null, null, null, true, 0, null, null, false);
    }

    /** Decodes audio track of source file into trimmed + speed-resampled 16-bit mono WAV. */
    private static int transcodeTrimmedWav(File input, File output, int startSec, int endSec, float speed) throws Exception {
        MediaExtractor extractor = new MediaExtractor();
        extractor.setDataSource(input.getAbsolutePath());
        int track = -1;
        MediaFormat format = null;
        for (int i = 0; i < extractor.getTrackCount(); i++) {
            MediaFormat f = extractor.getTrackFormat(i);
            String mime = f.getString(MediaFormat.KEY_MIME);
            if (mime != null && mime.startsWith("audio/")) {
                track = i;
                format = f;
                break;
            }
        }
        if (track < 0 || format == null) {
            extractor.release();
            throw new IllegalStateException("Аудиодорожка не найдена");
        }
        extractor.selectTrack(track);
        long startUs = startSec * 1_000_000L;
        long endUs = endSec * 1_000_000L;
        extractor.seekTo(startUs, MediaExtractor.SEEK_TO_CLOSEST_SYNC);

        String mime = format.getString(MediaFormat.KEY_MIME);
        MediaCodec codec = MediaCodec.createDecoderByType(mime);
        codec.configure(format, null, null, 0);
        codec.start();

        int sampleRate = format.containsKey(MediaFormat.KEY_SAMPLE_RATE) ? format.getInteger(MediaFormat.KEY_SAMPLE_RATE) : 44100;
        int channels = format.containsKey(MediaFormat.KEY_CHANNEL_COUNT) ? format.getInteger(MediaFormat.KEY_CHANNEL_COUNT) : 1;

        ByteArrayOutputStream pcmMono = new ByteArrayOutputStream();
        MediaCodec.BufferInfo info = new MediaCodec.BufferInfo();
        boolean inputDone = false;
        boolean outputDone = false;
        while (!outputDone) {
            if (!inputDone) {
                int inIdx = codec.dequeueInputBuffer(10_000);
                if (inIdx >= 0) {
                    ByteBuffer inBuf = codec.getInputBuffer(inIdx);
                    int sampleSize = extractor.readSampleData(inBuf, 0);
                    long sampleTime = extractor.getSampleTime();
                    if (sampleSize < 0 || sampleTime > endUs) {
                        codec.queueInputBuffer(inIdx, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM);
                        inputDone = true;
                    } else {
                        codec.queueInputBuffer(inIdx, 0, sampleSize, sampleTime, 0);
                        extractor.advance();
                    }
                }
            }
            int outIdx = codec.dequeueOutputBuffer(info, 10_000);
            if (outIdx >= 0) {
                ByteBuffer outBuf = codec.getOutputBuffer(outIdx);
                if (info.size > 0 && info.presentationTimeUs >= startUs) {
                    outBuf.position(info.offset);
                    outBuf.limit(info.offset + info.size);
                    byte[] chunk = new byte[info.size];
                    outBuf.get(chunk);
                    // Downmix stereo/multi-channel to mono 16-bit LE
                    int frameBytes = Math.max(2, channels * 2);
                    for (int i = 0; i + frameBytes <= chunk.length; i += frameBytes) {
                        int sum = 0;
                        for (int c = 0; c < channels; c++) {
                            int lo = chunk[i + c * 2] & 0xFF;
                            int hi = chunk[i + c * 2 + 1];
                            sum += (short) ((hi << 8) | lo);
                        }
                        short mono = (short) Math.max(Short.MIN_VALUE, Math.min(Short.MAX_VALUE, sum / channels));
                        pcmMono.write(mono & 0xFF);
                        pcmMono.write((mono >>> 8) & 0xFF);
                    }
                }
                codec.releaseOutputBuffer(outIdx, false);
                if ((info.flags & MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
                    outputDone = true;
                }
            } else if (outIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                MediaFormat of = codec.getOutputFormat();
                if (of.containsKey(MediaFormat.KEY_SAMPLE_RATE)) sampleRate = of.getInteger(MediaFormat.KEY_SAMPLE_RATE);
                if (of.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) channels = of.getInteger(MediaFormat.KEY_CHANNEL_COUNT);
            }
        }
        codec.stop();
        codec.release();
        extractor.release();

        byte[] rawMono = pcmMono.toByteArray();
        int targetRate = 16000;
        double ratio = (sampleRate / (double) targetRate) * NexogramVoiceGramMath.clampSpeed(speed);
        int inSamples = rawMono.length / 2;
        int outSamples = Math.max(1, (int) (inSamples / Math.max(0.25, ratio)));
        byte[] resampled = new byte[outSamples * 2];
        for (int i = 0; i < outSamples; i++) {
            int srcIdx = Math.min(inSamples - 1, (int) (i * ratio));
            resampled[i * 2] = rawMono[srcIdx * 2];
            resampled[i * 2 + 1] = rawMono[srcIdx * 2 + 1];
        }

        try (FileOutputStream fos = new FileOutputStream(output)) {
            writeWavHeader(fos, resampled.length, targetRate, 1, 16);
            fos.write(resampled);
        }
        return Math.max(1, Math.round(outSamples / (float) targetRate));
    }

    private static void writeWavHeader(FileOutputStream fos, int dataLen, int sampleRate, int channels, int bits) throws Exception {
        ByteBuffer h = ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN);
        h.put(new byte[]{'R', 'I', 'F', 'F'});
        h.putInt(36 + dataLen);
        h.put(new byte[]{'W', 'A', 'V', 'E', 'f', 'm', 't', ' '});
        h.putInt(16);
        h.putShort((short) 1);
        h.putShort((short) channels);
        h.putInt(sampleRate);
        h.putInt(sampleRate * channels * bits / 8);
        h.putShort((short) (channels * bits / 8));
        h.putShort((short) bits);
        h.put(new byte[]{'d', 'a', 't', 'a'});
        h.putInt(dataLen);
        fos.write(h.array());
    }
}
