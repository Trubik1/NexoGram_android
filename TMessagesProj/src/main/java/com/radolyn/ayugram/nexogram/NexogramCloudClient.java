package com.radolyn.ayugram.nexogram;

import android.content.Context;
import android.content.SharedPreferences;
import android.text.TextUtils;


import org.json.JSONArray;
import org.json.JSONObject;
import org.telegram.messenger.FileLog;



import java.util.concurrent.TimeUnit;

import okhttp3.MediaType;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.RequestBody;
import okhttp3.Response;

public class NexogramCloudClient {
    private static final String PREFS_NAME = "nexogram_cloud_prefs";
    private static final MediaType JSON_MT = MediaType.get("application/json; charset=utf-8");

    private static volatile NexogramCloudClient instance;


    private final SharedPreferences prefs;
    private final OkHttpClient http;
    private final OkHttpClient archiveHttp;

    private NexogramCloudClient(Context ctx) {
        prefs = ctx.getApplicationContext().getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        http = new OkHttpClient.Builder()
                .connectTimeout(15, TimeUnit.SECONDS)
                .readTimeout(60, TimeUnit.SECONDS)
                .writeTimeout(30, TimeUnit.SECONDS)
                .build();
        archiveHttp = http.newBuilder().followRedirects(false).followSslRedirects(false).build();
    }

    public static NexogramCloudClient getInstance(Context ctx) {
        if (instance == null) {
            synchronized (NexogramCloudClient.class) {
                if (instance == null) {
                    instance = new NexogramCloudClient(ctx);
                }
            }
        }
        return instance;
    }

    public String getServerUrl() {
        String u = prefs.getString("server_url", "");
        if (TextUtils.isEmpty(u)) {
            u = NexogramConfig.getCloudUrl();
        }
        return !TextUtils.isEmpty(u) ? u.trim().replaceAll("/+$", "") : "https://nexogram.onrender.com";
    }

    public void setServerUrl(String url) {
        prefs.edit().putString("server_url", url == null ? "" : url.trim().replaceAll("/+$", "")).apply();
    }

    public String getAuthToken() {
        String t = prefs.getString("auth_token", "");
        if (TextUtils.isEmpty(t)) {
            t = NexogramConfig.getCloudToken();
        }
        return t != null ? t.trim() : "";
    }

    public void setAuthToken(String token) {
        prefs.edit().putString("auth_token", token == null ? "" : token.trim()).apply();
    }

    public String getAiProvider() {
        return prefs.getString("ai_provider", "gemini");
    }

    public void setAiProvider(String provider) {
        prefs.edit().putString("ai_provider", provider == null ? "gemini" : provider.trim()).apply();
    }

    public String getAiApiKey() {
        return prefs.getString("ai_api_key", "");
    }

    public void setAiApiKey(String key) {
        prefs.edit().putString("ai_api_key", key == null ? "" : key.trim()).apply();
    }

    public String getAiModel() {
        return prefs.getString("ai_model", "");
    }

    public void setAiModel(String model) {
        prefs.edit().putString("ai_model", model == null ? "" : model.trim()).apply();
    }

    public String getAiBaseUrl() {
        return prefs.getString("ai_base_url", "");
    }

    public void setAiBaseUrl(String baseUrl) {
        prefs.edit().putString("ai_base_url", baseUrl == null ? "" : baseUrl.trim()).apply();
    }

    public boolean isConfigured() {
        return !TextUtils.isEmpty(getServerUrl()) && !TextUtils.isEmpty(getAuthToken());
    }

    private Request.Builder authed(String path) {
        return new Request.Builder()
                .url(getServerUrl() + path)
                .header("Authorization", "Bearer " + getAuthToken());
    }

    public boolean isCloudTgConnected() {
        if (!isConfigured()) return false;
        try (Response r = http.newCall(authed("/api/v1/status").get().build()).execute()) {
            if (!r.isSuccessful() || r.body() == null) return false;
            JSONObject obj = new JSONObject(r.body().string());
            return obj.optBoolean("tg_connected", false);
        } catch (Exception e) {
            FileLog.e(e);
            return false;
        }
    }

    public boolean getAlwaysOnline() {
        long[] st = getAlwaysOnlineState();
        return st != null && st[0] == 1L;
    }

    public long[] getAlwaysOnlineState() {
        if (!isConfigured()) return null;
        try (Response r = http.newCall(authed("/api/v1/always-online").get().build()).execute()) {
            if (!r.isSuccessful() || r.body() == null) return null;
            JSONObject obj = new JSONObject(r.body().string());
            boolean en = obj.optBoolean("enabled", false);
            long untilMs = obj.optLong("until_ms", 0L);
            return new long[]{en ? 1L : 0L, untilMs};
        } catch (Exception e) {
            FileLog.e(e);
            return null;
        }
    }

    public boolean setAlwaysOnline(boolean enabled) {
        return setAlwaysOnline(enabled, 0L);
    }

    public boolean setAlwaysOnline(boolean enabled, long untilMs) {
        if (!isConfigured()) return false;
        try {
            JSONObject body = new JSONObject();
            body.put("enabled", enabled);
            if (enabled && untilMs > 0L) {
                body.put("until_ms", untilMs);
            }
            Request req = authed("/api/v1/always-online")
                    .post(RequestBody.create(body.toString(), JSON_MT))
                    .build();
            try (Response r = http.newCall(req).execute()) {
                return r.isSuccessful();
            }
        } catch (Exception e) {
            FileLog.e(e);
            return false;
        }
    }

    public String getOnlineTrackerJson() {
        if (!isConfigured()) return null;
        try (Response r = http.newCall(authed("/api/v1/online-tracker").get().build()).execute()) {
            if (!r.isSuccessful() || r.body() == null) return null;
            return r.body().string();
        } catch (Exception e) {
            FileLog.e(e);
            return null;
        }
    }

    public boolean addOnlineTrackerUser(long userId, String label) {
        if (!isConfigured() || userId == 0L) return false;
        try {
            JSONObject body = new JSONObject();
            body.put("user_id", userId);
            body.put("label", label == null ? "" : label.trim());
            Request req = authed("/api/v1/online-tracker")
                    .post(RequestBody.create(body.toString(), JSON_MT))
                    .build();
            try (Response r = http.newCall(req).execute()) {
                return r.isSuccessful();
            }
        } catch (Exception e) {
            FileLog.e(e);
            return false;
        }
    }

    public boolean untrackOnlineTrackerUser(long userId) {
        if (!isConfigured() || userId == 0L) return false;
        try {
            Request req = authed("/api/v1/online-tracker?user_id=" + userId).delete().build();
            try (Response r = http.newCall(req).execute()) {
                return r.isSuccessful();
            }
        } catch (Exception e) {
            FileLog.e(e);
            return false;
        }
    }

    public boolean toggleAutoReply(long id, boolean enabled) {
        if (!isConfigured() || id <= 0L) return false;
        try {
            JSONObject body = new JSONObject();
            body.put("enabled", enabled);
            Request req = authed("/api/v1/auto-replies/" + id + "/toggle")
                    .post(RequestBody.create(body.toString(), JSON_MT))
                    .build();
            try (Response r = http.newCall(req).execute()) {
                return r.isSuccessful();
            }
        } catch (Exception e) {
            FileLog.e(e);
            return false;
        }
    }

    public String listAutoRepliesJson() {
        if (!isConfigured()) return null;
        try (Response r = http.newCall(authed("/api/v1/auto-replies").get().build()).execute()) {
            if (!r.isSuccessful() || r.body() == null) return null;
            return r.body().string();
        } catch (Exception e) {
            FileLog.e(e);
            return null;
        }
    }

    public boolean createAutoReply(long targetChatId, String targetLabel, String keywords, String replyText, boolean oneShot, boolean onlyNewChats, int ttlHours) {
        if (!isConfigured() || TextUtils.isEmpty(replyText)) return false;
        try {
            JSONObject body = new JSONObject();
            body.put("target_chat_id", targetChatId);
            body.put("target_label", targetLabel == null ? "" : targetLabel.trim());
            body.put("keywords", keywords == null ? "" : keywords.trim());
            body.put("reply_text", replyText.trim());
            body.put("one_shot", oneShot);
            body.put("only_new_chats", onlyNewChats);
            body.put("delay_sec", 4);
            body.put("send_typing", true);
            body.put("ttl_hours", ttlHours);
            Request req = authed("/api/v1/auto-replies")
                    .post(RequestBody.create(body.toString(), JSON_MT))
                    .build();
            try (Response r = http.newCall(req).execute()) {
                return r.isSuccessful();
            }
        } catch (Exception e) {
            FileLog.e(e);
            return false;
        }
    }

    public boolean deleteAutoReply(long id) {
        if (!isConfigured() || id <= 0L) return false;
        try {
            Request req = authed("/api/v1/auto-replies/" + id).delete().build();
            try (Response r = http.newCall(req).execute()) {
                return r.isSuccessful();
            }
        } catch (Exception e) {
            FileLog.e(e);
            return false;
        }
    }

    OkHttpClient archiveHttp() {
        return archiveHttp;
    }

    public JSONObject analyzeChatAi(String systemPrompt, JSONArray messages) {
        JSONObject out = new JSONObject();
        if (!isConfigured()) {
            try {
                out.put("ok", false);
                out.put("error", "Укажите Server URL и Sync Token в Настройках Nexogram");
            } catch (Exception ignored) {}
            return out;
        }
        String key = getAiApiKey();
        if (TextUtils.isEmpty(key)) {
            try {
                out.put("ok", false);
                out.put("error", "Укажите API-ключ ИИ в Настройках Nexogram");
            } catch (Exception ignored) {}
            return out;
        }
        try {
            JSONObject body = new JSONObject();
            body.put("provider", getAiProvider());
            body.put("api_key", key);
            body.put("model", getAiModel());
            body.put("base_url", getAiBaseUrl());
            body.put("system_prompt", systemPrompt);
            body.put("messages", messages);

            Request req = authed("/api/v1/ai/proxy")
                    .post(RequestBody.create(body.toString(), JSON_MT))
                    .build();
            try (Response r = http.newCall(req).execute()) {
                if (r.body() == null) {
                    out.put("ok", false);
                    out.put("error", "Пустой ответ от сервера (" + r.code() + ")");
                    return out;
                }
                String raw = r.body().string(); try { return new JSONObject(raw); } catch (Exception parseEx) { out.put("ok", false); out.put("error", "Ошибка сервера (" + r.code() + ")"); return out; }
            }
        } catch (Exception e) {
            try {
                out.put("ok", false);
                out.put("error", e.getMessage());
            } catch (Exception ignored) {}
            return out;
        }
    }

    public JSONArray listFakeNotifications() {
        if (!isConfigured()) return new JSONArray();
        try (Response r = http.newCall(authed("/api/v1/fake-notifications").get().build()).execute()) {
            if (!r.isSuccessful() || r.body() == null) return new JSONArray();
            JSONObject obj = new JSONObject(r.body().string());
            JSONArray arr = obj.optJSONArray("items");
            return arr != null ? arr : new JSONArray();
        } catch (Exception e) {
            FileLog.e(e);
            return new JSONArray();
        }
    }

    public long createFakeNotification(String senderName, String text, String avatarB64, long triggerAtUnix) {
        if (!isConfigured()) return -1L;
        try {
            JSONObject body = new JSONObject();
            body.put("sender_name", senderName);
            body.put("text", text);
            body.put("avatar_base64", avatarB64 == null ? "" : avatarB64);
            body.put("trigger_at_unix", triggerAtUnix);
            Request req = authed("/api/v1/fake-notifications")
                    .post(RequestBody.create(body.toString(), JSON_MT))
                    .build();
            try (Response r = http.newCall(req).execute()) {
                if (!r.isSuccessful()) return -1L;
                if (r.body() != null) {
                    JSONObject resp = new JSONObject(r.body().string());
                    return resp.optLong("id", -1L);
                }
                return -1L;
            }
        } catch (Exception e) {
            FileLog.e(e);
            return -1L;
        }
    }

    public void ackFakeNotification(long id, String target) {
        if (!isConfigured()) return;
        try {
            JSONObject body = new JSONObject();
            body.put("target", target);
            Request req = authed("/api/v1/fake-notifications/" + id + "/ack")
                    .post(RequestBody.create(body.toString(), JSON_MT))
                    .build();
            try (Response ignored = http.newCall(req).execute()) {}
        } catch (Exception e) {
            FileLog.e(e);
        }
    }

    public String listScheduledOnlineJson() {
        if (!isConfigured()) return null;
        try (Response r = http.newCall(authed("/api/v1/scheduled-online").get().build()).execute()) {
            if (!r.isSuccessful() || r.body() == null) return null;
            return r.body().string();
        } catch (Exception e) {
            FileLog.e(e);
            return null;
        }
    }

    public boolean createScheduledOnline(long executeAtUnixSec, int durationSec, String label) {
        if (!isConfigured()) return false;
        try {
            JSONObject body = new JSONObject();
            body.put("execute_at_unix", executeAtUnixSec);
            body.put("duration_sec", durationSec);
            body.put("label", label == null ? "" : label.trim());
            Request req = authed("/api/v1/scheduled-online")
                    .post(RequestBody.create(body.toString(), JSON_MT))
                    .build();
            try (Response r = http.newCall(req).execute()) {
                return r.isSuccessful();
            }
        } catch (Exception e) {
            FileLog.e(e);
            return false;
        }
    }

    public boolean deleteScheduledOnline(long id) {
        if (!isConfigured() || id <= 0L) return false;
        try (Response r = http.newCall(authed("/api/v1/scheduled-online?id=" + id).delete().build()).execute()) {
            return r.isSuccessful();
        } catch (Exception e) {
            FileLog.e(e);
            return false;
        }
    }

}

