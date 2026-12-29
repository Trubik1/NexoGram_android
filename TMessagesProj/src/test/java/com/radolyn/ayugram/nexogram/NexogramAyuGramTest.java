package com.radolyn.ayugram.nexogram;

import android.content.Context;
import android.content.SharedPreferences;

import org.junit.Before;
import org.junit.Test;
import org.telegram.messenger.ApplicationLoader;

import java.lang.reflect.Proxy;
import java.util.HashMap;
import java.util.Map;

import static org.junit.Assert.*;

public class NexogramAyuGramTest {

    private Map<String, Object> prefsMap;

    @Before
    public void setUp() {
        prefsMap = new HashMap<>();

        SharedPreferences.Editor editor = (SharedPreferences.Editor) Proxy.newProxyInstance(
                SharedPreferences.Editor.class.getClassLoader(),
                new Class<?>[]{SharedPreferences.Editor.class},
                (proxy, method, args) -> {
                    String name = method.getName();
                    if ("putBoolean".equals(name) || "putString".equals(name) || "putLong".equals(name) || "putInt".equals(name)) {
                        prefsMap.put((String) args[0], args[1]);
                        return proxy;
                    }
                    if ("remove".equals(name)) {
                        prefsMap.remove((String) args[0]);
                        return proxy;
                    }
                    if ("clear".equals(name)) {
                        prefsMap.clear();
                        return proxy;
                    }
                    if ("commit".equals(name)) {
                        return true;
                    }
                    return null;
                }
        );

        SharedPreferences prefs = (SharedPreferences) Proxy.newProxyInstance(
                SharedPreferences.class.getClassLoader(),
                new Class<?>[]{SharedPreferences.class},
                (proxy, method, args) -> {
                    String name = method.getName();
                    if ("edit".equals(name)) return editor;
                    if ("getBoolean".equals(name)) {
                        Object v = prefsMap.get((String) args[0]);
                        return v instanceof Boolean ? v : args[1];
                    }
                    if ("getString".equals(name)) {
                        Object v = prefsMap.get((String) args[0]);
                        return v instanceof String ? v : args[1];
                    }
                    if ("getLong".equals(name)) {
                        Object v = prefsMap.get((String) args[0]);
                        return v instanceof Long ? v : args[1];
                    }
                    if ("getInt".equals(name)) {
                        Object v = prefsMap.get((String) args[0]);
                        return v instanceof Integer ? v : args[1];
                    }
                    if ("contains".equals(name)) {
                        return prefsMap.containsKey((String) args[0]);
                    }
                    return null;
                }
        );

        ApplicationLoader.applicationContext = new android.content.ContextWrapper(null) {
            @Override
            public SharedPreferences getSharedPreferences(String name, int mode) {
                return prefs;
            }

            @Override
            public Context getApplicationContext() {
                return this;
            }
        };
    }

    @Test
    public void ghostMode_blocksReadTypingOnlineAndStories() {
        NexogramConfig.setGhostModeEnabled(false);
        NexogramConfig.setSendReadPackets(true);
        NexogramConfig.setSendUploadProgress(true);
        NexogramConfig.setSendOnlinePackets(true);
        NexogramConfig.setStoryGhostMode(false);
        NexogramConfig.setAlwaysOnline24x7(false);

        assertTrue(NexogramConfig.isSendReadPackets());
        assertTrue(NexogramConfig.isSendUploadProgress());
        assertTrue(NexogramConfig.isSendOnlinePackets());
        assertFalse(NexogramConfig.isStoryGhostMode());

        NexogramConfig.setGhostModeEnabled(true);
        assertFalse(NexogramConfig.isSendReadPackets());
        assertFalse(NexogramConfig.isSendUploadProgress());
        assertFalse(NexogramConfig.isSendOnlinePackets());
        assertTrue(NexogramConfig.isStoryGhostMode());
    }

    @Test
    public void allowNextReadPacket_isOneShot() {
        NexogramConfig.setAllowNextReadPacket(false);
        assertFalse(NexogramConfig.consumeAllowNextReadPacket());

        NexogramConfig.setAllowNextReadPacket(true);
        assertTrue(NexogramConfig.consumeAllowNextReadPacket());
        assertFalse(NexogramConfig.consumeAllowNextReadPacket());
    }

    @Test
    public void alwaysOnline_permanentAndTimedAndExpired() {
        NexogramConfig.setGhostModeEnabled(true);
        NexogramConfig.setAlwaysOnline24x7(true);
        assertTrue(NexogramConfig.isAlwaysOnlineActiveNow());
        assertTrue(NexogramConfig.isSendOnlinePackets());
        assertTrue(NexogramConfig.getAlwaysOnlineStatusSummary().contains("Постоянный онлайн"));

        NexogramConfig.setAlwaysOnlineTimed(20L * 60_000L);
        assertTrue(NexogramConfig.isAlwaysOnlineActiveNow());
        assertTrue(NexogramConfig.getAlwaysOnlineStatusSummary().contains("В сети ещё"));

        // Имитация истёкшего таймера (ghost_mode был сброшен при включении AlwaysOnline)
        prefsMap.put("always_online_until_ms", System.currentTimeMillis() - 5_000L);
        assertFalse(NexogramConfig.isAlwaysOnlineActiveNow());
        assertTrue(NexogramConfig.isSendOnlinePackets());
        assertEquals("Выключен", NexogramConfig.getAlwaysOnlineStatusSummary());

        // При включении режима призрака отправка онлайн-пакетов отключается
        NexogramConfig.setGhostModeEnabled(true);
        assertFalse(NexogramConfig.isSendOnlinePackets());
    }

    @Test
    public void spyAndForwardAndAiFlags_persistProperly() {
        NexogramConfig.setSaveDeletedMessages(true);
        NexogramConfig.setSaveEditedMessages(true);
        NexogramConfig.setHideAuthorOnForward(true);
        NexogramConfig.setMarkReadAfterSend(true);
        NexogramConfig.setUseScheduledMessages(true);
        NexogramConfig.setDisableAds(true);
        NexogramConfig.setAutoTranscribeVoice(true);

        assertTrue(NexogramConfig.isSaveDeletedMessages());
        assertTrue(NexogramConfig.isSaveEditedMessages());
        assertTrue(NexogramConfig.isHideAuthorOnForward());
        assertTrue(NexogramConfig.isMarkReadAfterSend());
        assertTrue(NexogramConfig.isUseScheduledMessages());
        assertTrue(NexogramConfig.isDisableAds());
        assertTrue(NexogramConfig.isAutoTranscribeVoice());

        NexogramConfig.setHideAuthorOnForward(false);
        assertFalse(NexogramConfig.isHideAuthorOnForward());

        NexogramConfig.setAiApiKey("");
        assertFalse(NexogramVoiceTranscriber.canUseAi());
        NexogramConfig.setAiApiKey("gsk_test_123456");
        assertTrue(NexogramVoiceTranscriber.canUseAi());
    }

    @Test
    public void elapsedTimeIsOptInAndIndependentOfGiftCaptions() {
        assertFalse(NexogramConfig.isElapsedTimeEnabled());
        assertTrue(NexogramConfig.isShowGiftCaptions());

        NexogramConfig.setElapsedTimeEnabled(true);
        assertTrue(NexogramConfig.isElapsedTimeEnabled());
        assertTrue(NexogramConfig.isShowGiftCaptions());

        NexogramConfig.setShowGiftCaptions(false);
        assertTrue(NexogramConfig.isElapsedTimeEnabled());
        assertFalse(NexogramConfig.isShowGiftCaptions());

        NexogramConfig.setElapsedTimeEnabled(false);
        assertFalse(NexogramConfig.isElapsedTimeEnabled());
        assertFalse(NexogramConfig.isShowGiftCaptions());
    }

    @Test
    public void layoutConverter_convertsEnRuAndRuEn() {
        assertEquals("привет", NexogramLayoutConverter.convert("ghbdtn"));
        assertEquals("Привет", NexogramLayoutConverter.convert("Ghbdtn"));
        assertEquals("ghbdtn", NexogramLayoutConverter.convert("привет"));
        assertEquals("как дела", NexogramLayoutConverter.convert("rfr ltkf"));
    }
}
