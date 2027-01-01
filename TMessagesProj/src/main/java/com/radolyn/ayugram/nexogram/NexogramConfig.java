package com.radolyn.ayugram.nexogram;

import android.content.Context;
import android.content.SharedPreferences;

import org.telegram.messenger.ApplicationLoader;

/**
 * Единая конфигурация функций AyuGram (Режим призрака, Шпион, Пересылка без автора)
 * и облачных сервисов Nexogram Cloud / AI / FakeNotify.
 */
public final class NexogramConfig {

    private static final String PREFS_NAME = "nexogram_config";
    private static volatile boolean allowNextReadPacket = false;
    private static volatile long lastLocalOnlineChangeMs = 0L;
    private static volatile boolean cloudPushPending = false;

    public static void setAllowNextReadPacket(boolean allow) {
        allowNextReadPacket = allow;
    }

    public static boolean peekAllowNextReadPacket() {
        return allowNextReadPacket;
    }

    public static boolean consumeAllowNextReadPacket() {
        if (allowNextReadPacket) {
            allowNextReadPacket = false;
            return true;
        }
        return false;
    }

    private NexogramConfig() {
    }

    private static SharedPreferences prefs() {
        return ApplicationLoader.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
    }

    // --- AyuGram Ghost Mode ---
    public static boolean isGhostModeEnabled() {
        return prefs().getBoolean("ghost_mode", false);
    }

    public static void setGhostModeEnabled(boolean v) {
        SharedPreferences.Editor ed = prefs().edit().putBoolean("ghost_mode", v);
        if (v) {
            ed.putBoolean("always_online_24x7", false);
            ed.putLong("always_online_until_ms", 0L);
        } else {
            // Ensure turning Ghost Mode off immediately restores normal read receipts (fixes stuck 1-checkmark).
            ed.putBoolean("send_read_packets", true);
        }
        ed.apply();
        notifyStatusUpdated();
        NexogramAlwaysOnlineManager.sync(false);
        if (v) {
            new Thread(() -> {
                try {
                    NexogramCloudClient.getInstance(ApplicationLoader.applicationContext).setAlwaysOnline(false, 0L);
                } catch (Throwable ignored) {}
            }).start();
        }
        pushTelegramStatusNow();
    }

    public static boolean isSendReadPackets() {
        return !isGhostModeEnabled() && prefs().getBoolean("send_read_packets", true);
    }

    public static boolean isSendReadPacketsRaw() {
        return prefs().getBoolean("send_read_packets", true);
    }

    public static void setSendReadPackets(boolean v) {
        prefs().edit().putBoolean("send_read_packets", v).apply();
    }

    public static boolean isSendUploadProgress() {
        return !isGhostModeEnabled() && prefs().getBoolean("send_upload_progress", true);
    }

    public static boolean isSendUploadProgressRaw() {
        return prefs().getBoolean("send_upload_progress", true);
    }

    public static void setSendUploadProgress(boolean v) {
        prefs().edit().putBoolean("send_upload_progress", v).apply();
    }

    public static boolean isSendOnlinePackets() {
        if (isGhostModeEnabled()) {
            return false;
        }
        if (isAlwaysOnlineActiveNow()) {
            return true;
        }
        return prefs().getBoolean("send_online_packets", true);
    }

    public static boolean isSendOnlinePacketsRaw() {
        return prefs().getBoolean("send_online_packets", true);
    }

    public static void setSendOnlinePackets(boolean v) {
        prefs().edit().putBoolean("send_online_packets", v).apply();
        notifyStatusUpdated();
        pushTelegramStatusNow();
    }

    public static void pushTelegramStatusNow() {
        try {
            org.telegram.messenger.AndroidUtilities.runOnUIThread(() -> {
                int acc = org.telegram.messenger.UserConfig.selectedAccount;
                org.telegram.messenger.MessagesController.getInstance(acc).nexogramPushStatusNow();
            });
        } catch (Throwable ignored) {
        }
    }

    public static boolean isStoryGhostMode() {
        return isGhostModeEnabled() || prefs().getBoolean("story_ghost_mode", false);
    }

    public static void setStoryGhostMode(boolean v) {
        prefs().edit().putBoolean("story_ghost_mode", v).apply();
    }

    public static boolean isMarkReadAfterSend() {
        return prefs().getBoolean("mark_read_after_send", true);
    }

    public static void setMarkReadAfterSend(boolean v) {
        prefs().edit().putBoolean("mark_read_after_send", v).apply();
    }

    public static boolean isUseScheduledMessages() {
        return prefs().getBoolean("use_scheduled_messages", false);
    }

    public static void setUseScheduledMessages(boolean v) {
        prefs().edit().putBoolean("use_scheduled_messages", v).apply();
    }

    // --- AyuGram Spy & Forward ---
    public static boolean isSaveDeletedMessages() {
        return prefs().getBoolean("save_deleted_messages", true);
    }

    public static void setSaveDeletedMessages(boolean v) {
        prefs().edit().putBoolean("save_deleted_messages", v).apply();
    }

    public static boolean isSaveEditedMessages() {
        return prefs().getBoolean("save_edited_messages", true);
    }

    public static void setSaveEditedMessages(boolean v) {
        prefs().edit().putBoolean("save_edited_messages", v).apply();
    }

    public static boolean isDisableAds() {
        return prefs().getBoolean("disable_ads", true);
    }

    public static void setDisableAds(boolean v) {
        prefs().edit().putBoolean("disable_ads", v).apply();
    }

    public static boolean isHideAuthorOnForward() {
        return prefs().getBoolean("hide_author_forward", false);
    }

    public static void setHideAuthorOnForward(boolean v) {
        prefs().edit().putBoolean("hide_author_forward", v).apply();
    }

    // --- Nexogram Cloud & AI ---
    public static String getCloudUrl() {
        return prefs().getString("cloud_url", "https://nexogram.onrender.com");
    }

    public static void setCloudUrl(String url) {
        prefs().edit().putString("cloud_url", url == null ? "" : url.trim()).apply();
    }

    public static String getCloudToken() {
        return prefs().getString("cloud_token", "");
    }

    public static void setCloudToken(String token) {
        prefs().edit().putString("cloud_token", token == null ? "" : token.trim()).apply();
    }

    public static boolean isAlwaysOnline24x7() {
        return isAlwaysOnlineActiveNow();
    }

    public static void setAlwaysOnline24x7(boolean v) {
        lastLocalOnlineChangeMs = System.currentTimeMillis();
        cloudPushPending = true;
        SharedPreferences.Editor ed = prefs().edit()
            .putBoolean("always_online_24x7", v)
            .putLong("always_online_until_ms", 0L);
        if (v) {
            ed.putBoolean("ghost_mode", false);
        }
        ed.apply();
        notifyStatusUpdated();
        NexogramAlwaysOnlineManager.sync(false);
        syncCloudAlwaysOnlineAsync(v, 0L);
    }

    public static void setAlwaysOnlineTimed(long durationMs) {
        long until = durationMs > 0 ? System.currentTimeMillis() + durationMs : 0L;
        lastLocalOnlineChangeMs = System.currentTimeMillis();
        cloudPushPending = true;
        prefs().edit()
            .putBoolean("always_online_24x7", true)
            .putLong("always_online_until_ms", until)
            .putBoolean("ghost_mode", false)
            .apply();
        notifyStatusUpdated();
        NexogramAlwaysOnlineManager.sync(false);
        syncCloudAlwaysOnlineAsync(true, until);
    }

    public static void applyCloudAlwaysOnline(boolean enabled, long untilMs) {
        if (cloudPushPending) {
            return;
        }
        if (System.currentTimeMillis() - lastLocalOnlineChangeMs < 60_000L) {
            return;
        }
        if (enabled && isGhostModeEnabled()) {
            return;
        }
        boolean curEn = prefs().getBoolean("always_online_24x7", false);
        long curUntil = prefs().getLong("always_online_until_ms", 0L);
        if (curEn == enabled && curUntil == untilMs) {
            return;
        }
        prefs().edit()
            .putBoolean("always_online_24x7", enabled)
            .putLong("always_online_until_ms", enabled ? Math.max(0L, untilMs) : 0L)
            .apply();
        notifyStatusUpdated();
        NexogramAlwaysOnlineManager.sync(false);
    }

    public static void notifyStatusUpdated() {
        try {
            org.telegram.messenger.AndroidUtilities.runOnUIThread(() -> {
                int acc = org.telegram.messenger.UserConfig.selectedAccount;
                org.telegram.messenger.NotificationCenter.getInstance(acc)
                        .postNotificationName(org.telegram.messenger.NotificationCenter.updateInterfaces,
                                org.telegram.messenger.MessagesController.UPDATE_MASK_STATUS);
            });
        } catch (Throwable ignored) {
        }
    }

    private static void syncCloudAlwaysOnlineAsync(boolean enabled, long untilMs) {
        final long changeStamp = lastLocalOnlineChangeMs;
        new Thread(() -> {
            long[] delays = new long[]{0L, 2500L, 6000L, 12000L};
            for (long d : delays) {
                if (lastLocalOnlineChangeMs != changeStamp) {
                    return;
                }
                if (d > 0L) {
                    try { Thread.sleep(d); } catch (InterruptedException ignored) { return; }
                }
                try {
                    NexogramCloudClient cloud = NexogramCloudClient.getInstance(ApplicationLoader.applicationContext);
                    boolean ok = cloud.setAlwaysOnline(enabled, untilMs);
                    if (ok) {
                        if (lastLocalOnlineChangeMs == changeStamp) {
                            cloudPushPending = false;
                        }
                        if (enabled && !cloud.isCloudTgConnected()) {
                            org.telegram.messenger.AndroidUtilities.runOnUIThread(() ->
                                android.widget.Toast.makeText(
                                    ApplicationLoader.applicationContext,
                                    "Сервис на телефоне активен (на сервере Render аккаунт ТГ не подключён)",
                                    android.widget.Toast.LENGTH_LONG
                                ).show()
                            );
                        }
                        return;
                    }
                } catch (Throwable ignored) {
                }
            }
            if (lastLocalOnlineChangeMs == changeStamp) {
                cloudPushPending = false;
            }
        }, "NexogramCloudOnlineSync").start();
    }

    public static long getAlwaysOnlineUntilMs() {
        return prefs().getLong("always_online_until_ms", 0L);
    }

    public static boolean isAlwaysOnlineActiveNow() {
        if (!prefs().getBoolean("always_online_24x7", false)) {
            return false;
        }
        long until = prefs().getLong("always_online_until_ms", 0L);
        if (until > 0L && System.currentTimeMillis() >= until) {
            prefs().edit()
                .putBoolean("always_online_24x7", false)
                .putLong("always_online_until_ms", 0L)
                .apply();
            return false;
        }
        return true;
    }

    public static String getAlwaysOnlineStatusSummary() {
        if (!isAlwaysOnlineActiveNow()) {
            return "Выключен";
        }
        long until = getAlwaysOnlineUntilMs();
        if (until <= 0L) {
            return "Постоянный онлайн (пока не выключите)";
        }
        long remMs = Math.max(0L, until - System.currentTimeMillis());
        long totalMin = (remMs + 59_999L) / 60_000L;
        long hours = totalMin / 60L;
        long mins = totalMin % 60L;
        if (hours > 0) {
            return "В сети ещё " + hours + " ч " + mins + " мин";
        }
        return "В сети ещё " + Math.max(1L, mins) + " мин";
    }

    public static String getAiProvider() {
        return prefs().getString("ai_provider", "gemini");
    }

    public static void setAiProvider(String p) {
        prefs().edit().putString("ai_provider", p == null ? "gemini" : p.trim()).apply();
    }

    public static String getAiApiKey() {
        return prefs().getString("ai_api_key", "");
    }

    public static void setAiApiKey(String key) {
        prefs().edit().putString("ai_api_key", key == null ? "" : key.trim()).apply();
    }

    public static boolean isAutoTranscribeVoice() {
        return prefs().getBoolean("auto_transcribe_voice", true);
    }

    public static void setAutoTranscribeVoice(boolean v) {
        prefs().edit().putBoolean("auto_transcribe_voice", v).apply();
    }

    public static boolean isLiveDictationEnabled() {
        return prefs().getBoolean("live_dictation_enabled", true);
    }

    public static void setLiveDictationEnabled(boolean v) {
        prefs().edit().putBoolean("live_dictation_enabled", v).apply();
    }

    public static String getDictationLanguage() {
        return prefs().getString("dictation_language", "ru");
    }

    public static void setDictationLanguage(String lang) {
        prefs().edit().putString("dictation_language", lang == null ? "ru" : lang.trim()).apply();
    }

    public static boolean isDictationSplitParagraphs() {
        return prefs().getBoolean("dictation_split_paragraphs", true);
    }

    public static void setDictationSplitParagraphs(boolean v) {
        prefs().edit().putBoolean("dictation_split_paragraphs", v).apply();
    }

    public static boolean isVoiceTranscribeCloudMode() {
        return prefs().getBoolean("voice_transcribe_cloud_mode", false);
    }

    public static void setVoiceTranscribeCloudMode(boolean cloud) {
        prefs().edit().putBoolean("voice_transcribe_cloud_mode", cloud).apply();
    }

    public static int getLastOnlineTimestampSec() {
        return prefs().getInt("last_real_online_sec", 0);
    }

    public static void setLastOnlineTimestampSec(int sec) {
        if (sec > 0) {
            prefs().edit().putInt("last_real_online_sec", sec).apply();
        }
    }

    // --- Secret Vault (Скрытый Сейф) ---
    public static String getVaultPin() {
        return prefs().getString("vault_pin", "");
    }

    public static void setVaultPin(String pin) {
        prefs().edit().putString("vault_pin", pin == null ? "" : pin.trim()).apply();
    }

    public static boolean hasVaultPin() {
        return !getVaultPin().isEmpty();
    }

    public static java.util.Set<Long> getVaultChatIds() {
        java.util.Set<Long> out = new java.util.HashSet<>();
        String raw = prefs().getString("vault_chat_ids", "");
        if (raw == null || raw.trim().isEmpty()) return out;
        for (String part : raw.split(",")) {
            try {
                long id = Long.parseLong(part.trim());
                if (id != 0L) out.add(id);
            } catch (NumberFormatException ignored) {
            }
        }
        return out;
    }

    public static boolean isChatInVault(long dialogId) {
        return dialogId != 0L && getVaultChatIds().contains(dialogId);
    }

    public static void setChatInVault(long dialogId, boolean inVault) {
        if (dialogId == 0L) return;
        java.util.Set<Long> set = getVaultChatIds();
        if (inVault) {
            set.add(dialogId);
        } else {
            set.remove(dialogId);
        }
        StringBuilder sb = new StringBuilder();
        for (Long id : set) {
            if (sb.length() > 0) sb.append(',');
            sb.append(id);
        }
        prefs().edit().putString("vault_chat_ids", sb.toString()).apply();
    }

    public static boolean isElapsedTimeEnabled() {
        return prefs().getBoolean("show_elapsed_time", false);
    }

    public static void setElapsedTimeEnabled(boolean enabled) {
        prefs().edit().putBoolean("show_elapsed_time", enabled).apply();
    }

    public static boolean isShowGiftCaptions() {
        return prefs().getBoolean("show_gift_captions", true);
    }

    public static void setShowGiftCaptions(boolean v) {
        prefs().edit().putBoolean("show_gift_captions", v).apply();
    }

    public static final int DELETE_ANIM_OFF = 0;
    public static final int DELETE_ANIM_THANOS = 1;
    public static final int DELETE_ANIM_SHATTER = 2;
    public static final int DELETE_ANIM_PEEL = 3;
    public static final int DELETE_ANIM_BLOCKS = 4;
    public static final int DELETE_ANIM_SAND = 5;
    public static final int DELETE_ANIM_DROP = NexogramDeleteMotion.DROP;
    public static final int DELETE_ANIM_FOLD = NexogramDeleteMotion.FOLD;
    public static final int DELETE_ANIM_VORTEX = NexogramDeleteMotion.VORTEX;
    public static final int DELETE_ANIM_SURF = NexogramDeleteMotion.SURF;
    public static final int DELETE_ANIM_CRT = NexogramDeleteMotion.CRT;

    public static int getDeleteAnimationStyle() {
        if (prefs().contains("delete_anim_style")) {
            int style = prefs().getInt("delete_anim_style", DELETE_ANIM_SHATTER);
            return style >= DELETE_ANIM_OFF && style <= DELETE_ANIM_CRT ? style : DELETE_ANIM_SHATTER;
        }
        return prefs().getBoolean("black_hole_delete", true) ? DELETE_ANIM_SHATTER : DELETE_ANIM_OFF;
    }

    public static int getDeleteAnimationSpeed() {
        return NexogramDeleteMotion.speed(prefs().getInt("delete_anim_speed", 100));
    }

    public static void setDeleteAnimationStyle(int style) {
        setDeleteAnimation(style, getDeleteAnimationSpeed());
    }

    public static void setDeleteAnimation(int style, int speed) {
        int clamped = Math.max(DELETE_ANIM_OFF, Math.min(DELETE_ANIM_CRT, style));
        prefs().edit()
                .putInt("delete_anim_style", clamped)
                .putInt("delete_anim_speed", NexogramDeleteMotion.speed(speed))
                .putBoolean("black_hole_delete", clamped != DELETE_ANIM_OFF)
                .apply();
    }

    public static int getDeleteShatterCount() {
        return Math.max(12, Math.min(120, prefs().getInt("delete_shatter_count", 48)));
    }

    public static void setDeleteShatterCount(int count) {
        int clamped = Math.max(12, Math.min(120, count));
        prefs().edit().putInt("delete_shatter_count", clamped).apply();
    }

    public static boolean isBlackHoleDeleteEnabled() {
        return getDeleteAnimationStyle() != DELETE_ANIM_OFF;
    }

    public static void setBlackHoleDeleteEnabled(boolean v) {
        setDeleteAnimationStyle(v ? DELETE_ANIM_SHATTER : DELETE_ANIM_OFF);
    }

    // --- mokaGram & staticGram features ---
    public static boolean isBubbleInputEnabled() {
        return prefs().getBoolean("moka_bubble_input", true);
    }

    public static void setBubbleInputEnabled(boolean v) {
        prefs().edit().putBoolean("moka_bubble_input", v).apply();
    }

    public static boolean isSquircleBubblesEnabled() {
        return prefs().getBoolean("moka_squircle_bubbles", true);
    }

    public static void setSquircleBubblesEnabled(boolean v) {
        prefs().edit().putBoolean("moka_squircle_bubbles", v).apply();
    }

    public static boolean isRoundedChatListEnabled() {
        return prefs().getBoolean("moka_rounded_chat_list", true);
    }

    public static void setRoundedChatListEnabled(boolean v) {
        prefs().edit().putBoolean("moka_rounded_chat_list", v).apply();
    }

    public static boolean isMusicIslandEnabled() {
        return prefs().getBoolean("moka_music_island", true);
    }

    public static void setMusicIslandEnabled(boolean v) {
        prefs().edit().putBoolean("moka_music_island", v).apply();
    }

    public static boolean isLocalPremiumEnabled() {
        return prefs().getBoolean("static_local_premium", true);
    }

    public static void setLocalPremiumEnabled(boolean v) {
        prefs().edit().putBoolean("static_local_premium", v).apply();
    }

    public static String getYandexMusicToken() {
        return prefs().getString("yandex_music_token", "");
    }

    public static void setYandexMusicToken(String token) {
        prefs().edit().putString("yandex_music_token", token == null ? "" : token.trim()).apply();
    }

    public static boolean isAntiTtlEnabled() {
        return prefs().getBoolean("anti_ttl_save", true);
    }

    public static void setAntiTtlEnabled(boolean v) {
        prefs().edit().putBoolean("anti_ttl_save", v).apply();
    }

    public static NexogramQrStyle getQrStyle() {
        return NexogramQrStyle.fromKey(prefs().getString("qr_sapphire_style", null));
    }

    public static void setQrStyle(NexogramQrStyle style) {
        prefs().edit().putString("qr_sapphire_style", style.key).apply();
    }

    // Never open SharedPreferences from a paint loop once the immutable snapshot is available.
    private static volatile NexogramDesign currentDesign;
    private static volatile Context designContext;

    public static NexogramDesign getDesign() {
        Context context = ApplicationLoader.applicationContext;
        if (context == null) return NexogramDesign.DEFAULT;
        NexogramDesign value = currentDesign;
        if (value != null && designContext == context) return value;
        synchronized (NexogramConfig.class) {
            if (currentDesign == null || designContext != context) {
                currentDesign = NexogramDesign.read(prefs().getAll());
                designContext = context;
            }
            return currentDesign;
        }
    }

    public static void setDesign(NexogramDesign design) {
        setDesign(design, null);
    }

    /** Apply or undo the entire Studio draft in a single preferences edit. */
    static synchronized void setDesign(NexogramDesign design, NexogramDesign.Shape shape) {
        SharedPreferences.Editor editor = prefs().edit();
        if (shape != null) editor.putString("design_expressive_shape", shape.key);
        for (NexogramDesign.Slot slot : NexogramDesign.Slot.values()) {
            int value = design.raw(slot);
            if (value == NexogramDesign.INHERIT) editor.remove(slot.key);
            else editor.putInt(slot.key, value);
        }
        for (NexogramDesign.Level level : NexogramDesign.Level.values()) {
            int value = design.level(level);
            if (value < 0) editor.remove(level.key);
            else editor.putInt(level.key, value);
        }
        editor.apply();
        currentDesign = design;
        designContext = ApplicationLoader.applicationContext;
    }

    static NexogramSwatches getSwatches() {
        return NexogramSwatches.read(prefs().getString("design_swatches_v1", ""));
    }

    static synchronized boolean updateSwatches(int color, boolean pin) {
        NexogramSwatches swatches = getSwatches();
        if (pin) {
            if (!swatches.toggle(color)) return false;
        } else {
            swatches.remember(color);
        }
        prefs().edit().putString("design_swatches_v1", swatches.serialize()).apply();
        return true;
    }

    static String themeLibraryData() {
        return prefs().getString("design_library_v1", "");
    }

    static synchronized boolean setThemeLibrary(String expected, NexogramThemeLibrary library) {
        if (!themeLibraryData().equals(expected)) return false;
        prefs().edit().putString("design_library_v1", library.serialize()).apply();
        return true;
    }

    public static NexogramDesign.Shape getExpressiveShape() {
        return NexogramDesign.Shape.fromKey(prefs().getString("design_expressive_shape", null));
    }

    public static void setExpressiveShape(NexogramDesign.Shape shape) {
        NexogramDesign.Shape target = shape == null ? NexogramDesign.Shape.CIRCLE : shape;
        prefs().edit().putString("design_expressive_shape", target.key).apply();
    }

    public static int getVoiceRecordColor() {
        return getDesign().color(NexogramDesign.Slot.VOICE, 0);
    }

    public static void setVoiceRecordColor(int argb) {
        NexogramDesign d = getDesign();
        setDesign(argb == 0 ? d.theme(NexogramDesign.Slot.VOICE) : d.withColor(NexogramDesign.Slot.VOICE, argb));
    }

    // --- Per-chat Ghost Mode (Призрак в конкретном чате) ---
    public static java.util.Set<Long> getGhostChatIds() {
        java.util.Set<Long> out = new java.util.HashSet<>();
        String raw = prefs().getString("ghost_chat_ids", "");
        if (raw == null || raw.trim().isEmpty()) return out;
        for (String part : raw.split(",")) {
            try {
                long id = Long.parseLong(part.trim());
                if (id != 0L) out.add(id);
            } catch (NumberFormatException ignored) {
            }
        }
        return out;
    }

    public static boolean isChatGhostEnabled(long dialogId) {
        return dialogId != 0L && getGhostChatIds().contains(dialogId);
    }

    public static void setChatGhostEnabled(long dialogId, boolean enabled) {
        if (dialogId == 0L) return;
        java.util.Set<Long> set = getGhostChatIds();
        if (enabled) set.add(dialogId);
        else set.remove(dialogId);
        StringBuilder sb = new StringBuilder();
        for (Long id : set) {
            if (sb.length() > 0) sb.append(',');
            sb.append(id);
        }
        prefs().edit().putString("ghost_chat_ids", sb.toString()).apply();
    }

    public static boolean isSendReadPacketsForDialog(long dialogId) {
        return NexogramOnlineStatusPolicy.shouldSendReadForDialog(isSendReadPackets(), isChatGhostEnabled(dialogId));
    }

    public static boolean isSendUploadProgressForDialog(long dialogId) {
        return NexogramOnlineStatusPolicy.shouldSendTypingForDialog(isSendUploadProgress(), isChatGhostEnabled(dialogId));
    }

    // --- No Referral (#1402), Link Preview (#1435), Music Theme (#1431) ---
    public static boolean isNoReferralEnabled() {
        return prefs().getBoolean("no_referral_enabled", true);
    }

    public static void setNoReferralEnabled(boolean v) {
        prefs().edit().putBoolean("no_referral_enabled", v).apply();
    }

    public static boolean isLinkPreviewEnabled() {
        return prefs().getBoolean("link_preview_enabled", true);
    }

    public static void setLinkPreviewEnabled(boolean v) {
        prefs().edit().putBoolean("link_preview_enabled", v).apply();
    }

    public static boolean isMusicThemeEnabled() {
        return prefs().getBoolean("music_theme_enabled", false);
    }

    public static boolean isMusicThemeOverrideEnabled() {
        return prefs().getBoolean("music_theme_override_accent", false);
    }

    public static void setMusicThemeEnabled(boolean enabled) {
        setMusicTheme(enabled, isMusicThemeOverrideEnabled());
    }

    public static void setMusicTheme(boolean enabled, boolean overrideStudio) {
        prefs().edit().putBoolean("music_theme_enabled", enabled)
                .putBoolean("music_theme_override_accent", enabled && overrideStudio).apply();
        NexogramMusicTheme.refresh();
    }

    public static int getRoundVideoFlashColor() {
        return NexogramRoundVideoFlash.normalizeColor(
                prefs().getInt("round_video_flash_color", NexogramRoundVideoFlash.DEFAULT_COLOR));
    }

    public static void setRoundVideoFlashColor(int argb) {
        prefs().edit().putInt("round_video_flash_color", NexogramRoundVideoFlash.normalizeColor(argb)).apply();
    }

    public static int getRoundVideoFaceFx() {
        return NexogramRoundFaceFx.normalizeMode(
                prefs().getInt("round_video_face_fx", NexogramRoundFaceFx.MODE_OFF));
    }

    public static void setRoundVideoFaceFx(int mode) {
        prefs().edit().putInt("round_video_face_fx", NexogramRoundFaceFx.normalizeMode(mode)).apply();
    }

    public static boolean isGiftMarketEnabled() {
        return prefs().getBoolean("gift_market_enabled", true);
    }

    public static void setGiftMarketEnabled(boolean enabled) {
        prefs().edit().putBoolean("gift_market_enabled", enabled).apply();
    }

    public static boolean isNewProfileDesignEnabled() {
        return prefs().getBoolean("new_profile_design_enabled", true);
    }

    public static void setNewProfileDesignEnabled(boolean enabled) {
        prefs().edit().putBoolean("new_profile_design_enabled", enabled).apply();
    }

    public static boolean isRoundVideoIphoneMode() {
        return prefs().getBoolean("round_video_iphone_mode", false);
    }

    public static void setRoundVideoIphoneMode(boolean enabled) {
        prefs().edit().putBoolean("round_video_iphone_mode", enabled).apply();
    }

    public static boolean isRoundVideoBakeShapeEnabled() {
        return prefs().getBoolean("round_video_bake_shape", false);
    }

    public static void setRoundVideoBakeShapeEnabled(boolean enabled) {
        prefs().edit().putBoolean("round_video_bake_shape", enabled).apply();
    }
}
