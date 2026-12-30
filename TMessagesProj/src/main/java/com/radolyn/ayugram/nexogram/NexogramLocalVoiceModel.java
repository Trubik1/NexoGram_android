package com.radolyn.ayugram.nexogram;

import android.content.Context;
import android.media.MediaCodec;
import android.media.MediaExtractor;
import android.media.MediaFormat;
import android.text.TextUtils;

import org.json.JSONArray;
import org.json.JSONObject;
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
import java.util.zip.GZIPInputStream;

/**
 * Локальная офлайн-модель распознавания речи Telegram TinyASR (en-ru-uk, ~34 МБ, INT4 Zipformer + Silero VAD)
 * с поддержкой реального времени (streaming) и фолбэком на whisper.cpp (ggml-tiny-q5_1.bin).
 */
public final class NexogramLocalVoiceModel {

    // Telegram TinyASR (primary engine: ~5.1% WER RU, live streaming + Silero VAD + punctuation)
    public static final String TINYASR_ASR_FILE = "en-ru-uk.tzf";
    public static final String TINYASR_VAD_FILE = "silero_vad.onnx";
    public static final String TINYASR_PARA_FILE = "tinypar.tpar";

    public static final String TINYASR_ASR_URL = "https://huggingface.co/TelegramMessenger/TinyASR/resolve/main/models/en-ru-uk.tzf.gz";
    public static final String TINYASR_VAD_URL = "https://huggingface.co/TelegramMessenger/TinyASR/resolve/main/models/silero_vad.onnx.gz";
    public static final String TINYASR_PARA_URL = "https://huggingface.co/TelegramMessenger/TinyASR/resolve/main/models/tinypar.tpar.gz";

    private static final long MIN_ASR_BYTES = 20L * 1024L * 1024L;
    private static final long MIN_VAD_BYTES = 500L * 1024L;
    private static final long MIN_PARA_BYTES = 200L * 1024L;

    // Legacy Whisper fallback
    public static final String MODEL_FILE_NAME = "ggml-tiny-q5_1.bin";
    public static final String MODEL_URL = "https://huggingface.co/ggerganov/whisper.cpp/resolve/main/ggml-tiny-q5_1.bin";
    private static final long MIN_VALID_BYTES = 15L * 1024L * 1024L;

    private static volatile boolean whisperLibLoaded = false;
    private static volatile boolean tinyAsrLibLoaded = false;
    private static final java.util.concurrent.atomic.AtomicBoolean TINY_DOWNLOADING = new java.util.concurrent.atomic.AtomicBoolean(false);

    public static boolean isDownloading() {
        return TINY_DOWNLOADING.get();
    }

    public interface DownloadCallback {
        void onProgress(int percent, long downloadedBytes, long totalBytes);
        void onComplete(boolean success, String error);
    }

    private NexogramLocalVoiceModel() {
    }

    private static synchronized void ensureWhisperLoaded() {
        if (!whisperLibLoaded) {
            System.loadLibrary("nexowhisper");
            whisperLibLoaded = true;
        }
    }

    private static synchronized void ensureTinyAsrLoaded() {
        if (!tinyAsrLibLoaded) {
            System.loadLibrary("nexotinyasr");
            tinyAsrLibLoaded = true;
        }
    }

    private static File getTinyAsrDir() {
        Context ctx = ApplicationLoader.applicationContext;
        File dir = new File(ctx.getFilesDir(), "nexogram_tinyasr");
        if (!dir.exists()) {
            //noinspection ResultOfMethodCallIgnored
            dir.mkdirs();
        }
        return dir;
    }

    public static File getTinyAsrFile() {
        return new File(getTinyAsrDir(), TINYASR_ASR_FILE);
    }

    public static File getTinyVadFile() {
        return new File(getTinyAsrDir(), TINYASR_VAD_FILE);
    }

    public static File getTinyParaFile() {
        return new File(getTinyAsrDir(), TINYASR_PARA_FILE);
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

    public static boolean isTinyAsrReady() {
        File asr = getTinyAsrFile();
        File vad = getTinyVadFile();
        return asr.exists() && asr.length() >= MIN_ASR_BYTES
                && vad.exists() && vad.length() >= MIN_VAD_BYTES;
    }

    public static boolean isWhisperReady() {
        File f = getModelFile();
        return f.exists() && f.length() >= MIN_VALID_BYTES;
    }

    public static boolean isModelReady() {
        return isTinyAsrReady() || isWhisperReady();
    }

    public static String getModelStatusSummary() {
        if (isTinyAsrReady()) {
            long bytes = getTinyAsrFile().length() + getTinyVadFile().length();
            if (getTinyParaFile().exists()) bytes += getTinyParaFile().length();
            long mb = Math.max(1L, bytes / (1024L * 1024L));
            return "TinyASR RU/EN/UK скачана (" + mb + " МБ, лайв)";
        }
        if (isWhisperReady()) {
            long mb = Math.max(1L, getModelFile().length() / (1024L * 1024L));
            return "Whisper (" + mb + " МБ) · нажмите для TinyASR RU";
        }
        return "Не скачана (TinyASR RU/EN/UK ~34 МБ, лайв)";
    }

    public static boolean deleteModel() {
        try {
            if (tinyAsrLibLoaded) {
                nativeTinyAsrFree();
            }
        } catch (Throwable ignored) {}
        boolean ok = true;
        File[] files = new File[]{getTinyAsrFile(), getTinyVadFile(), getTinyParaFile(), getModelFile()};
        for (File f : files) {
            if (f.exists() && !f.delete()) {
                ok = false;
            }
        }
        return ok;
    }

    public static void downloadModelAsync(DownloadCallback cb) {
        if (!TINY_DOWNLOADING.compareAndSet(false, true)) {
            if (cb != null) cb.onComplete(false, "Загрузка уже выполняется");
            return;
        }
        new Thread(() -> {
            try {
                // Approximate total download bytes (compressed gz): 33.4 + 1.94 + 0.71 MB
                long totalEst = 36_052_622L;
                downloadGzipped(TINYASR_ASR_URL, getTinyAsrFile(), MIN_ASR_BYTES, 0L, 33_400_935L, totalEst, cb);
                downloadGzipped(TINYASR_VAD_URL, getTinyVadFile(), MIN_VAD_BYTES, 33_400_935L, 1_936_861L, totalEst, cb);
                try {
                    downloadGzipped(TINYASR_PARA_URL, getTinyParaFile(), MIN_PARA_BYTES, 35_337_796L, 714_826L, totalEst, cb);
                } catch (Throwable paraErr) {
                    FileLog.e(paraErr);
                }
                if (cb != null) cb.onComplete(true, null);
            } catch (Throwable t) {
                FileLog.e(t);
                if (cb != null) cb.onComplete(false, t.getMessage());
            } finally {
                TINY_DOWNLOADING.set(false);
            }
        }, "NexogramTinyAsrDownload").start();
    }

    private static void downloadGzipped(
            String urlStr,
            File target,
            long minValidBytes,
            long baseDone,
            long estPartBytes,
            long totalEst,
            DownloadCallback cb
    ) throws Exception {
        File tmp = new File(target.getParentFile(), target.getName() + ".tmp");
        HttpURLConnection conn = null;
        try {
            conn = (HttpURLConnection) new URL(urlStr).openConnection();
            conn.setInstanceFollowRedirects(true);
            conn.setConnectTimeout(15000);
            conn.setReadTimeout(60000);
            conn.setRequestProperty("User-Agent", "Nexogram-Android");
            int code = conn.getResponseCode();
            if (code < 200 || code >= 300) {
                throw new IllegalStateException("HTTP " + code + " для " + target.getName());
            }
            long contentLen = conn.getContentLengthLong();
            long partTotal = contentLen > 0 ? contentLen : estPartBytes;
            final long[] compressedRead = new long[]{0L};
            final int[] lastPct = new int[]{-1};

            InputStream rawIn = conn.getInputStream();
            InputStream countingIn = new InputStream() {
                @Override
                public int read() throws java.io.IOException {
                    int b = rawIn.read();
                    if (b >= 0) {
                        compressedRead[0]++;
                    }
                    return b;
                }

                @Override
                public int read(byte[] b, int off, int len) throws java.io.IOException {
                    int r = rawIn.read(b, off, len);
                    if (r > 0) {
                        compressedRead[0] += r;
                        if (cb != null && totalEst > 0) {
                            long overall = Math.min(totalEst, baseDone + Math.min(partTotal, compressedRead[0]));
                            int pct = (int) Math.min(99L, (overall * 100L) / totalEst);
                            if (pct != lastPct[0]) {
                                lastPct[0] = pct;
                                cb.onProgress(pct, overall, totalEst);
                            }
                        }
                    }
                    return r;
                }

                @Override
                public void close() throws java.io.IOException {
                    rawIn.close();
                }
            };

            try (GZIPInputStream gz = new GZIPInputStream(countingIn, 32768);
                 FileOutputStream out = new FileOutputStream(tmp)) {
                byte[] buf = new byte[32768];
                int r;
                while ((r = gz.read(buf)) != -1) {
                    out.write(buf, 0, r);
                }
                out.flush();
            }
            if (tmp.length() < minValidBytes) {
                //noinspection ResultOfMethodCallIgnored
                tmp.delete();
                throw new IllegalStateException("Файл " + target.getName() + " повреждён");
            }
            if (target.exists()) {
                //noinspection ResultOfMethodCallIgnored
                target.delete();
            }
            if (!tmp.renameTo(target)) {
                throw new IllegalStateException("Не удалось сохранить " + target.getName());
            }
        } catch (Throwable t) {
            if (tmp.exists()) {
                //noinspection ResultOfMethodCallIgnored
                tmp.delete();
            }
            throw t;
        } finally {
            if (conn != null) conn.disconnect();
        }
    }

    public static String transcribeAudioFile(File mediaFile) throws Exception {
        if (isTinyAsrReady()) {
            try {
                ensureTinyAsrLoaded();
                float[] pcm16k = decodeToMono16kFloat(mediaFile);
                if (pcm16k.length == 0) {
                    return "";
                }
                String paraPath = getTinyParaFile().exists() ? getTinyParaFile().getAbsolutePath() : "";
                String json = nativeTinyAsrTranscribeFile(
                        getTinyAsrFile().getAbsolutePath(),
                        getTinyVadFile().getAbsolutePath(),
                        paraPath,
                        pcm16k,
                        "ru,en,uk"
                );
                return extractJoinedTextFromWordsJson(json);
            } catch (Throwable t) {
                FileLog.e(t);
                if (!isWhisperReady()) throw t;
            }
        }
        if (!isWhisperReady()) {
            throw new IllegalStateException("LOCAL_MODEL_NOT_READY");
        }
        ensureWhisperLoaded();
        float[] pcm16k = decodeToMono16kFloat(mediaFile);
        if (pcm16k.length == 0) {
            return "";
        }
        String text = nativeTranscribePcm(getModelFile().getAbsolutePath(), pcm16k, "auto");
        return text == null ? "" : text.trim();
    }

    public static final class LiveSession {
        private long handle;
        private int pushedSamples;
        private final StringBuilder committed = new StringBuilder();
        private String lastPartial = "";

        public synchronized boolean start() {
            if (!isTinyAsrReady()) return false;
            try {
                ensureTinyAsrLoaded();
                String paraPath = getTinyParaFile().exists() ? getTinyParaFile().getAbsolutePath() : "";
                handle = nativeTinyAsrSessionStart(
                        getTinyAsrFile().getAbsolutePath(),
                        getTinyVadFile().getAbsolutePath(),
                        paraPath,
                        "ru,en,uk",
                        "ru"
                );
                pushedSamples = 0;
                committed.setLength(0);
                lastPartial = "";
                return handle != 0L;
            } catch (Throwable t) {
                FileLog.e(t);
                handle = 0L;
                return false;
            }
        }

        public synchronized String pushAudioFileDelta(File audioFile) {
            if (handle == 0L || audioFile == null || !audioFile.exists()) return getCurrentText();
            try {
                float[] full = decodeToMono16kFloat(audioFile);
                if (full.length <= pushedSamples + 800) {
                    return getCurrentText();
                }
                int deltaLen = full.length - pushedSamples;
                float[] delta = new float[deltaLen];
                System.arraycopy(full, pushedSamples, delta, 0, deltaLen);
                pushedSamples = full.length;
                String eventsJson = nativeTinyAsrSessionPush(handle, delta);
                applyEvents(eventsJson);
            } catch (Throwable ignored) {}
            return getCurrentText();
        }

        public synchronized String finish() {
            if (handle == 0L) return getCurrentText();
            try {
                String eventsJson = nativeTinyAsrSessionFinish(handle);
                applyEvents(eventsJson);
            } catch (Throwable ignored) {}
            return getCurrentText();
        }

        public synchronized void release() {
            if (handle != 0L) {
                try {
                    nativeTinyAsrSessionFree(handle);
                } catch (Throwable ignored) {}
                handle = 0L;
            }
        }

        public synchronized String getCurrentText() {
            String c = committed.toString().trim();
            String p = lastPartial != null ? lastPartial.trim() : "";
            if (c.isEmpty()) return p;
            if (p.isEmpty()) return c;
            return c + " " + p;
        }

        private void applyEvents(String eventsJson) {
            if (TextUtils.isEmpty(eventsJson)) return;
            try {
                JSONArray arr = new JSONArray(eventsJson);
                for (int i = 0; i < arr.length(); i++) {
                    JSONObject ev = arr.optJSONObject(i);
                    if (ev == null) continue;
                    String type = ev.optString("type", "");
                    if ("commit".equals(type)) {
                        String chunk = joinWordsArray(ev.optJSONArray("words"));
                        if (!chunk.isEmpty()) {
                            if (committed.length() > 0 && !chunk.startsWith("\n")) committed.append(' ');
                            committed.append(chunk);
                        }
                        lastPartial = "";
                    } else if ("replace".equals(type)) {
                        committed.setLength(0);
                        String chunk = joinWordsArray(ev.optJSONArray("words"));
                        if (!chunk.isEmpty()) committed.append(chunk);
                        lastPartial = "";
                    } else if ("partial".equals(type)) {
                        String open = joinWordsArray(ev.optJSONArray("open"));
                        String tail = joinWordsArray(ev.optJSONArray("tail"));
                        if (!open.isEmpty() && !tail.isEmpty()) {
                            lastPartial = open + " " + tail;
                        } else {
                            lastPartial = !open.isEmpty() ? open : tail;
                        }
                    }
                }
            } catch (Throwable ignored) {}
        }
    }

    private static String extractJoinedTextFromWordsJson(String json) {
        if (TextUtils.isEmpty(json)) return "";
        try {
            JSONArray arr = new JSONArray(json);
            return joinWordsArray(arr);
        } catch (Throwable ignored) {
            return "";
        }
    }

    private static String joinWordsArray(JSONArray words) {
        if (words == null || words.length() == 0) return "";
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < words.length(); i++) {
            JSONObject w = words.optJSONObject(i);
            if (w == null) continue;
            String txt = w.optString("text", "");
            if (txt.isEmpty()) continue;
            boolean join = w.optBoolean("join", false);
            if (sb.length() > 0 && !join && !txt.startsWith("\n")) {
                sb.append(' ');
            }
            sb.append(txt);
        }
        return sb.toString().trim();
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
        int pcmEncoding = android.media.AudioFormat.ENCODING_PCM_16BIT;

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
                    if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.N
                            && outFmt.containsKey(MediaFormat.KEY_PCM_ENCODING)) {
                        pcmEncoding = outFmt.getInteger(MediaFormat.KEY_PCM_ENCODING);
                    }
                }
            }
        } finally {
            codec.stop();
            codec.release();
            extractor.release();
        }

        byte[] raw = pcmOut.toByteArray();
        int safeChannels = Math.max(1, channels);
        boolean isFloat = pcmEncoding == android.media.AudioFormat.ENCODING_PCM_FLOAT;
        int bytesPerSample = isFloat ? 4 : 2;
        int totalFrames = raw.length / (bytesPerSample * safeChannels);
        if (totalFrames == 0) {
            return new float[0];
        }
        ByteBuffer bb = ByteBuffer.wrap(raw).order(ByteOrder.LITTLE_ENDIAN);
        float[] mono = new float[totalFrames];
        for (int i = 0; i < totalFrames; i++) {
            float sum = 0f;
            for (int ch = 0; ch < safeChannels; ch++) {
                sum += isFloat ? bb.getFloat() : (bb.getShort() / 32768.0f);
            }
            mono[i] = sum / safeChannels;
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

    private static native String nativeTinyAsrInit(String asrPath, String vadPath, String paraPath);
    private static native void nativeTinyAsrFree();
    private static native String nativeTinyAsrTranscribeFile(String asrPath, String vadPath, String paraPath, float[] pcm16k, String langs);
    private static native long nativeTinyAsrSessionStart(String asrPath, String vadPath, String paraPath, String langs, String startLang);
    private static native String nativeTinyAsrSessionPush(long handle, float[] pcm16k);
    private static native String nativeTinyAsrSessionFinish(long handle);
    private static native void nativeTinyAsrSessionFree(long handle);
    private static native String nativeTranscribePcm(String modelPath, float[] pcm16k, String lang);
}
