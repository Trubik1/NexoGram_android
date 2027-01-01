package com.radolyn.ayugram.nexogram;

import android.text.TextUtils;
import android.util.Base64;

import org.json.JSONArray;
import org.json.JSONObject;
import org.telegram.messenger.FileLog;
import org.telegram.messenger.MessageObject;
import org.telegram.tgnet.RequestDelegate;
import org.telegram.tgnet.TLRPC;
import org.telegram.tlgen.TLGen_messages_TranscribedAudio;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;

/**
 * Расшифровка голосовых сообщений и видеокружков через настроенного ИИ-провайдера (Gemini / Groq / OpenAI)
 * без требования Telegram Premium.
 */
public final class NexogramVoiceTranscriber {

    private NexogramVoiceTranscriber() {
    }

    public static boolean canUseAi() {
        String key = NexogramConfig.getAiApiKey();
        return key != null && !key.trim().isEmpty();
    }

    public static void transcribeFile(String mediaPath, MessageObject messageObject, RequestDelegate onComplete) {
        new Thread(() -> {
            try {
                if (TextUtils.isEmpty(mediaPath)) {
                    fail(onComplete, "FILE_NOT_FOUND");
                    return;
                }
                File f = new File(mediaPath);
                if (!f.exists() || f.length() == 0) {
                    fail(onComplete, "FILE_EMPTY");
                    return;
                }
                String apiKey = NexogramConfig.getAiApiKey();
                boolean hasKey = !TextUtils.isEmpty(apiKey);
                boolean hasNativeTinyAsr = false;
                try {
                    hasNativeTinyAsr = org.telegram.ui.Dictation.DictationAsr.anyDownloaded();
                } catch (Throwable ignored) {}
                boolean hasLocal = NexogramLocalVoiceModel.isModelReady();
                if (!hasKey && !hasNativeTinyAsr && !hasLocal) {
                    fail(onComplete, "NO_API_KEY");
                    return;
                }

                String text = null;
                if (hasNativeTinyAsr && !NexogramConfig.isVoiceTranscribeCloudMode()) {
                    try {
                        java.util.concurrent.CountDownLatch latch = new java.util.concurrent.CountDownLatch(1);
                        String[] out = new String[1];
                        org.telegram.ui.Dictation.DictationAsr.transcribeFile(
                                f.getAbsolutePath(),
                                null,
                                (t, words, done) -> {
                                    if (done) {
                                        out[0] = t;
                                        latch.countDown();
                                    }
                                }
                        );
                        latch.await(90, java.util.concurrent.TimeUnit.SECONDS);
                        if (out[0] != null && !out[0].trim().isEmpty()) {
                            text = out[0].trim();
                        }
                    } catch (Throwable nativeErr) {
                        FileLog.e(nativeErr);
                    }
                }
                if (text == null && hasKey) {
                    try {
                        String provider = NexogramConfig.getAiProvider();
                        if (apiKey.startsWith("gsk_")) {
                            provider = "groq";
                        } else if (apiKey.startsWith("AIza")) {
                            provider = "gemini";
                        }
                        if ("groq".equalsIgnoreCase(provider)) {
                            text = callWhisper("https://api.groq.com/openai/v1/audio/transcriptions", apiKey, "whisper-large-v3-turbo", f);
                        } else if ("openai".equalsIgnoreCase(provider)) {
                            text = callWhisper("https://api.openai.com/v1/audio/transcriptions", apiKey, "whisper-1", f);
                        } else {
                            String mime = (messageObject != null && messageObject.isRoundVideo()) ? "video/mp4" : "audio/ogg";
                            text = callGemini(apiKey, f, mime);
                        }
                    } catch (Throwable cloudErr) {
                        if (!hasLocal) throw cloudErr;
                        FileLog.e(cloudErr);
                    }
                }
                if (text == null && hasLocal) {
                    text = NexogramLocalVoiceModel.transcribeAudioFile(f);
                }

                TLGen_messages_TranscribedAudio res = new TLGen_messages_TranscribedAudio();
                res.text = text == null ? "" : text.trim();
                res.pending = false;
                res.transcription_id = System.currentTimeMillis();
                onComplete.run(res, null);
            } catch (Throwable t) {
                FileLog.e(t);
                fail(onComplete, "AI_TRANSCRIBE_ERROR");
            }
        }, "NexogramVoiceTranscribe").start();
    }

    private static void fail(RequestDelegate onComplete, String code) {
        TLRPC.TL_error err = new TLRPC.TL_error();
        err.text = code;
        onComplete.run(null, err);
    }

    private static byte[] readAll(File f) throws Exception {
        try (FileInputStream in = new FileInputStream(f); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            byte[] buf = new byte[8192];
            int r;
            while ((r = in.read(buf)) != -1) {
                out.write(buf, 0, r);
            }
            return out.toByteArray();
        }
    }

    private static String readResponse(HttpURLConnection conn) throws Exception {
        int code = conn.getResponseCode();
        InputStream stream = code >= 400 ? conn.getErrorStream() : conn.getInputStream();
        if (stream == null) return "";
        try (ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            byte[] buf = new byte[4096];
            int r;
            while ((r = stream.read(buf)) != -1) {
                out.write(buf, 0, r);
            }
            String s = new String(out.toByteArray(), StandardCharsets.UTF_8);
            if (code >= 400) {
                throw new IllegalStateException("HTTP " + code + ": " + s);
            }
            return s;
        }
    }

    private static String guessAudioMime(String fileName) {
        if (fileName == null) return "audio/ogg";
        String lower = fileName.toLowerCase(java.util.Locale.ROOT);
        if (lower.endsWith(".mp4")) return "video/mp4";
        if (lower.endsWith(".m4a")) return "audio/mp4";
        if (lower.endsWith(".mp3")) return "audio/mpeg";
        if (lower.endsWith(".wav")) return "audio/wav";
        return "audio/ogg";
    }

    private static String callWhisper(String endpoint, String apiKey, String model, File file) throws Exception {
        String boundary = "----NexogramBoundary" + System.currentTimeMillis();
        HttpURLConnection conn = (HttpURLConnection) new URL(endpoint).openConnection();
        try {
            conn.setRequestMethod("POST");
            conn.setConnectTimeout(15000);
            conn.setReadTimeout(45000);
            conn.setDoOutput(true);
            conn.setRequestProperty("Authorization", "Bearer " + apiKey);
            conn.setRequestProperty("Content-Type", "multipart/form-data; boundary=" + boundary);

            byte[] fileBytes = readAll(file);
            String mimeType = guessAudioMime(file.getName());
            try (OutputStream os = conn.getOutputStream()) {
                String partModel = "--" + boundary + "\r\n"
                        + "Content-Disposition: form-data; name=\"model\"\r\n\r\n"
                        + model + "\r\n";
                os.write(partModel.getBytes(StandardCharsets.UTF_8));

                String partFileHeader = "--" + boundary + "\r\n"
                        + "Content-Disposition: form-data; name=\"file\"; filename=\"" + file.getName() + "\"\r\n"
                        + "Content-Type: " + mimeType + "\r\n\r\n";
                os.write(partFileHeader.getBytes(StandardCharsets.UTF_8));
                os.write(fileBytes);
                os.write(("\r\n--" + boundary + "--\r\n").getBytes(StandardCharsets.UTF_8));
            }

            String raw = readResponse(conn);
            return new JSONObject(raw).optString("text", "");
        } finally {
            conn.disconnect();
        }
    }

    private static String callGemini(String apiKey, File file, String mimeType) throws Exception {
        byte[] bytes = readAll(file);
        String b64 = Base64.encodeToString(bytes, Base64.NO_WRAP);

        JSONObject inlineData = new JSONObject();
        inlineData.put("mime_type", mimeType);
        inlineData.put("data", b64);

        JSONArray parts = new JSONArray();
        parts.put(new JSONObject().put("text", "Дословно расшифруй речь из этого аудио на языке оригинала. Верни только расшифрованный текст без пояснений."));
        parts.put(new JSONObject().put("inline_data", inlineData));

        JSONObject body = new JSONObject();
        body.put("contents", new JSONArray().put(new JSONObject().put("parts", parts)));

        URL url = new URL("https://generativelanguage.googleapis.com/v1beta/models/gemini-2.5-flash:generateContent?key=" + apiKey);
        HttpURLConnection conn = (HttpURLConnection) url.openConnection();
        try {
            conn.setRequestMethod("POST");
            conn.setConnectTimeout(15000);
            conn.setReadTimeout(45000);
            conn.setDoOutput(true);
            conn.setRequestProperty("Content-Type", "application/json");
            try (OutputStream os = conn.getOutputStream()) {
                os.write(body.toString().getBytes(StandardCharsets.UTF_8));
            }

            String raw = readResponse(conn);
            JSONObject root = new JSONObject(raw);
            JSONArray candidates = root.optJSONArray("candidates");
            if (candidates != null && candidates.length() > 0) {
                JSONObject content = candidates.getJSONObject(0).optJSONObject("content");
                if (content != null) {
                    JSONArray respParts = content.optJSONArray("parts");
                    if (respParts != null && respParts.length() > 0) {
                        return respParts.getJSONObject(0).optString("text", "");
                    }
                }
            }
            return "";
        } finally {
            conn.disconnect();
        }
    }
}
