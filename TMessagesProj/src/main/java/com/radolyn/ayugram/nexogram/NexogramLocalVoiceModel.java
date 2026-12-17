package com.radolyn.ayugram.nexogram;

import android.content.Context;
import android.media.MediaCodec;
import android.media.MediaExtractor;
import android.media.MediaFormat;

import org.telegram.messenger.ApplicationLoader;
import org.telegram.messenger.FileLog;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;

/**
 * Локальная офлайн-модель Whisper (ggml-tiny-q5_1.bin, ~32 МБ) для расшифровки ГС и кружков без API-ключа.
 */
public final class NexogramLocalVoiceModel {

    public static final String MODEL_FILE_NAME = "ggml-tiny-q5_1.bin";
    public static final String MODEL_URL = "https://huggingface.co/ggerganov/whisper.cpp/resolve/main/ggml-tiny-q5_1.bin";
    private static final long MIN_VALID_BYTES = 15L * 1024L * 1024L;

    private static volatile boolean libLoaded = false;

    public interface DownloadCallback {
        void onProgress(int percent, long downloadedBytes, long totalBytes);
        void onComplete(boolean success, String error);
    }

    private NexogramLocalVoiceModel() {
    }

    private static synchronized void ensureLibLoaded() {
        if (!libLoaded) {
            System.loadLibrary("nexowhisper");
            libLoaded = true;
        }
    }

    public static File getModelFile() {
        Context ctx = ApplicationLoader.applicationContext;
        File dir = new File(ctx.getFilesDir(), "nexogram_whisper");
        if (!dir.exists()) {
            //noinspection ResultOfMethodCallIgnored
            dir.mkdirs();
        }
        return new File(dir, MODEL_FILE_NAME);
    }

    public static boolean isModelReady() {
        File f = getModelFile();
        return f.exists() && f.length() >= MIN_VALID_BYTES;
    }

    public static String getModelStatusSummary() {
        File f = getModelFile();
        if (f.exists() && f.length() >= MIN_VALID_BYTES) {
            long mb = Math.max(1L, f.length() / (1024L * 1024L));
            return "Скачана (" + mb + " МБ, офлайн)";
        }
        return "Не скачана (~32 МБ, нажмите для загрузки)";
    }

    public static boolean deleteModel() {
        File f = getModelFile();
        return !f.exists() || f.delete();
    }

    public static void downloadModelAsync(DownloadCallback cb) {
        new Thread(() -> {
            File target = getModelFile();
            File tmp = new File(target.getParentFile(), MODEL_FILE_NAME + ".tmp");
            HttpURLConnection conn = null;
            try {
                URL url = new URL(MODEL_URL);
                conn = (HttpURLConnection) url.openConnection();
                conn.setInstanceFollowRedirects(true);
                conn.setConnectTimeout(15000);
                conn.setReadTimeout(60000);
                conn.setRequestProperty("User-Agent", "Nexogram-Android");
                int code = conn.getResponseCode();
                if (code < 200 || code >= 300) {
                    if (cb != null) cb.onComplete(false, "HTTP " + code);
                    return;
                }
                long total = conn.getContentLengthLong();
                long downloaded = 0L;
                int lastPct = -1;
                try (InputStream in = conn.getInputStream(); FileOutputStream out = new FileOutputStream(tmp)) {
                    byte[] buf = new byte[32768];
                    int r;
                    while ((r = in.read(buf)) != -1) {
                        out.write(buf, 0, r);
                        downloaded += r;
                        if (cb != null && total > 0) {
                            int pct = (int) Math.min(100L, (downloaded * 100L) / total);
                            if (pct != lastPct) {
                                lastPct = pct;
                                cb.onProgress(pct, downloaded, total);
                            }
                        }
                    }
                    out.flush();
                }
                if (tmp.length() < MIN_VALID_BYTES) {
                    //noinspection ResultOfMethodCallIgnored
                    tmp.delete();
                    if (cb != null) cb.onComplete(false, "Файл модели повреждён");
                    return;
                }
                if (target.exists()) {
                    //noinspection ResultOfMethodCallIgnored
                    target.delete();
                }
                if (!tmp.renameTo(target)) {
                    if (cb != null) cb.onComplete(false, "Ошибка сохранения файла");
                    return;
                }
                if (cb != null) cb.onComplete(true, null);
            } catch (Throwable t) {
                FileLog.e(t);
                //noinspection ResultOfMethodCallIgnored
                if (tmp.exists()) tmp.delete();
                if (cb != null) cb.onComplete(false, t.getMessage());
            } finally {
                if (conn != null) conn.disconnect();
            }
        }, "NexogramModelDownload").start();
    }

    public static String transcribeAudioFile(File mediaFile) throws Exception {
        if (!isModelReady()) {
            throw new IllegalStateException("LOCAL_MODEL_NOT_READY");
        }
        ensureLibLoaded();
        float[] pcm16k = decodeToMono16kFloat(mediaFile);
        if (pcm16k.length == 0) {
            return "";
        }
        String text = nativeTranscribePcm(getModelFile().getAbsolutePath(), pcm16k, "auto");
        return text == null ? "" : text.trim();
    }

    private static float[] decodeToMono16kFloat(File file) throws Exception {
        MediaExtractor extractor = new MediaExtractor();
        extractor.setDataSource(file.getAbsolutePath());
        int audioTrack = -1;
        MediaFormat format = null;
        for (int i = 0; i < extractor.getTrackCount(); i++) {
            MediaFormat f = extractor.getTrackFormat(i);
            String mime = f.getString(MediaFormat.KEY_MIME);
            if (mime != null && mime.startsWith("audio/")) {
                audioTrack = i;
                format = f;
                break;
            }
        }
        if (audioTrack < 0 || format == null) {
            extractor.release();
            return new float[0];
        }
        extractor.selectTrack(audioTrack);
        String mime = format.getString(MediaFormat.KEY_MIME);
        int sampleRate = format.containsKey(MediaFormat.KEY_SAMPLE_RATE) ? format.getInteger(MediaFormat.KEY_SAMPLE_RATE) : 48000;
        int channels = format.containsKey(MediaFormat.KEY_CHANNEL_COUNT) ? format.getInteger(MediaFormat.KEY_CHANNEL_COUNT) : 1;

        MediaCodec codec = MediaCodec.createDecoderByType(mime);
        codec.configure(format, null, null, 0);
        codec.start();

        ByteArrayOutputStream pcmOut = new ByteArrayOutputStream();
        MediaCodec.BufferInfo info = new MediaCodec.BufferInfo();
        boolean inputDone = false;
        boolean outputDone = false;

        try {
            while (!outputDone) {
                if (!inputDone) {
                    int inIdx = codec.dequeueInputBuffer(10_000);
                    if (inIdx >= 0) {
                        ByteBuffer inBuf = codec.getInputBuffer(inIdx);
                        int sampleSize = inBuf != null ? extractor.readSampleData(inBuf, 0) : -1;
                        if (sampleSize < 0) {
                            codec.queueInputBuffer(inIdx, 0, 0, 0L, MediaCodec.BUFFER_FLAG_END_OF_STREAM);
                            inputDone = true;
                        } else {
                            codec.queueInputBuffer(inIdx, 0, sampleSize, extractor.getSampleTime(), 0);
                            extractor.advance();
                        }
                    }
                }
                int outIdx = codec.dequeueOutputBuffer(info, 10_000);
                if (outIdx >= 0) {
                    if (info.size > 0) {
                        ByteBuffer outBuf = codec.getOutputBuffer(outIdx);
                        if (outBuf != null) {
                            outBuf.position(info.offset);
                            outBuf.limit(info.offset + info.size);
                            byte[] chunk = new byte[info.size];
                            outBuf.get(chunk);
                            pcmOut.write(chunk);
                        }
                    }
                    codec.releaseOutputBuffer(outIdx, false);
                    if ((info.flags & MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
                        outputDone = true;
                    }
                } else if (outIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                    MediaFormat outFmt = codec.getOutputFormat();
                    if (outFmt.containsKey(MediaFormat.KEY_SAMPLE_RATE)) {
                        sampleRate = outFmt.getInteger(MediaFormat.KEY_SAMPLE_RATE);
                    }
                    if (outFmt.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) {
                        channels = outFmt.getInteger(MediaFormat.KEY_CHANNEL_COUNT);
                    }
                }
            }
        } finally {
            codec.stop();
            codec.release();
            extractor.release();
        }

        byte[] raw = pcmOut.toByteArray();
        int totalFrames = raw.length / (2 * Math.max(1, channels));
        if (totalFrames == 0) {
            return new float[0];
        }
        ByteBuffer bb = ByteBuffer.wrap(raw).order(ByteOrder.LITTLE_ENDIAN);
        float[] mono = new float[totalFrames];
        for (int i = 0; i < totalFrames; i++) {
            float sum = 0f;
            for (int ch = 0; ch < channels; ch++) {
                sum += bb.getShort() / 32768.0f;
            }
            mono[i] = sum / channels;
        }

        if (sampleRate == 16000) {
            return mono;
        }
        double ratio = (double) sampleRate / 16000.0;
        int outLen = Math.max(1, (int) Math.floor(totalFrames / ratio));
        float[] resampled = new float[outLen];
        for (int i = 0; i < outLen; i++) {
            double srcPos = i * ratio;
            int idx0 = (int) srcPos;
            int idx1 = Math.min(totalFrames - 1, idx0 + 1);
            float frac = (float) (srcPos - idx0);
            resampled[i] = mono[idx0] * (1.0f - frac) + mono[idx1] * frac;
        }
        return resampled;
    }

    private static native String nativeTranscribePcm(String modelPath, float[] pcm16k, String lang);
}
