package com.radolyn.ayugram.nexogram;

import org.junit.Test;

import java.util.List;

import static org.junit.Assert.*;

/**
 * TDD unit tests written BEFORE implementing:
 * 1) Online status / Ghost Mode / Profile status policy
 * 2) Chat Analysis interactive weekday & month math and Russian formatting
 *
 * Pure JVM tests (zero Android framework dependency) for instant execution.
 */
public class NexogramOnlineAndStatsTest {

    // --- 1. Own Profile / Ghost Mode / Online Status Policy ---

    @Test
    public void selfProfile_showsOnlineOnlyWhenServerOnlineAndGhostOff() {
        int now = 1_700_000_000;
        // Normal online: ghost off, sendOnline on, server expires in future
        assertTrue(NexogramOnlineStatusPolicy.shouldShowSelfOnline(
                false, true, false, now + 300, now));
        // Always-online active: ghost off, sendOnline on, even if cached expires is old
        assertTrue(NexogramOnlineStatusPolicy.shouldShowSelfOnline(
                false, true, true, now - 3600, now));
    }

    @Test
    public void selfProfile_showsLastSeenWhenGhostOnOrSendOnlineOff() {
        int now = 1_700_000_000;
        // Ghost ON must NEVER show online even if server expires is future or alwaysOnline flag somehow lingered
        assertFalse(NexogramOnlineStatusPolicy.shouldShowSelfOnline(
                true, true, false, now + 300, now));
        assertFalse(NexogramOnlineStatusPolicy.shouldShowSelfOnline(
                true, false, true, now + 300, now));
        // sendOnlinePackets OFF must NEVER show online
        assertFalse(NexogramOnlineStatusPolicy.shouldShowSelfOnline(
                false, false, false, now + 300, now));
    }

    @Test
    public void selfProfile_showsLastSeenWhenActuallyOfflineInTelegram() {
        int now = 1_700_000_000;
        // This is the exact bug the user hit: Ghost OFF, AlwaysOnline OFF, Telegram says "last seen 1h ago"
        // Own profile used to hardcode "Online" — must show last seen!
        assertFalse(NexogramOnlineStatusPolicy.shouldShowSelfOnline(
                false, true, false, now - 3600, now));
        // Expires == 0 (unknown/empty status) should not fake "Online"
        assertFalse(NexogramOnlineStatusPolicy.shouldShowSelfOnline(
                false, true, false, 0, now));
    }

    @Test
    public void statusPush_ghostOffSendsOnlineImmediatelyAndGhostOnSendsOffline() {
        // Turning ghost OFF with sendOnline ON -> immediate updateStatus(offline=false)
        assertFalse(NexogramOnlineStatusPolicy.computeTargetOfflineFlag(false, true, false));
        // Turning ghost ON -> immediate updateStatus(offline=true)
        assertTrue(NexogramOnlineStatusPolicy.computeTargetOfflineFlag(true, true, false));
        // Ghost ON overrides alwaysOnline flag (safety)
        assertTrue(NexogramOnlineStatusPolicy.computeTargetOfflineFlag(true, true, true));
        // Ghost OFF + sendOnline OFF + alwaysOnline OFF -> offline=true
        assertTrue(NexogramOnlineStatusPolicy.computeTargetOfflineFlag(false, false, false));
        // Ghost OFF + alwaysOnline ON -> offline=false
        assertFalse(NexogramOnlineStatusPolicy.computeTargetOfflineFlag(false, false, true));
    }

    @Test
    public void offlineSentFlag_matchesRequestOfflineValue() {
        // Old bug in MessagesController.java:10699 always set offlineSent = false even when req.offline == true
        assertTrue(NexogramOnlineStatusPolicy.nextOfflineSentAfterSuccess(true));
        assertFalse(NexogramOnlineStatusPolicy.nextOfflineSentAfterSuccess(false));
    }

    // --- 2. Chat Analysis Math & Readable Russian Labels ---

    @Test
    public void formatPercent_and_spacedCounts() {
        assertEquals("0%", NexogramChatStatsMath.formatPercent(0, 0));
        assertEquals("0%", NexogramChatStatsMath.formatPercent(0, 100));
        assertEquals("25.0%", NexogramChatStatsMath.formatPercent(25, 100));
        assertEquals("21.4%", NexogramChatStatsMath.formatPercent(1420, 6635));
        assertEquals("100.0%", NexogramChatStatsMath.formatPercent(50, 50));

        assertEquals("0", NexogramChatStatsMath.formatCountSpaced(0));
        assertEquals("42", NexogramChatStatsMath.formatCountSpaced(42));
        assertEquals("1 420", NexogramChatStatsMath.formatCountSpaced(1420));
        assertEquals("12 450", NexogramChatStatsMath.formatCountSpaced(12450));
        assertEquals("1 000 000", NexogramChatStatsMath.formatCountSpaced(1_000_000));
    }

    @Test
    public void russianMonthLabels_areHumanReadableNotNumericCodes() {
        assertEquals("сен '26", NexogramChatStatsMath.formatRussianMonthShort("2026-09"));
        assertEquals("окт '26", NexogramChatStatsMath.formatRussianMonthShort("2026-10"));
        assertEquals("ноя '26", NexogramChatStatsMath.formatRussianMonthShort("2026-11"));
        assertEquals("янв '27", NexogramChatStatsMath.formatRussianMonthShort("2027-01"));

        assertEquals("Сентябрь 2026", NexogramChatStatsMath.formatRussianMonthLong("2026-09"));
        assertEquals("Октябрь 2026", NexogramChatStatsMath.formatRussianMonthLong("2026-10"));
        assertEquals("Ноябрь 2026", NexogramChatStatsMath.formatRussianMonthLong("2026-11"));
    }

    @Test
    public void weekdayPercentagesAndSummary_includeCountShareAndDeltaVsAvg() {
        // Mon..Sun sum = 700, avg = 100 per day
        int[] wd = new int[]{80, 90, 100, 150, 120, 100, 60};
        float[] pcts = NexogramChatStatsMath.buildPercentages(wd);
        assertEquals(7, pcts.length);
        float sum = 0f;
        for (float p : pcts) sum += p;
        assertEquals(100f, sum, 0.2f);
        assertEquals(150f / 700f * 100f, pcts[3], 0.05f);

        String thu = NexogramChatStatsMath.formatWeekdaySummary(wd, 3);
        assertTrue("Expected Чт in: " + thu, thu.contains("Чт"));
        assertTrue("Expected count 150 in: " + thu, thu.contains("150"));
        assertTrue("Expected 21.4% in: " + thu, thu.contains("21.4%"));
        assertTrue("Expected +50% vs average in: " + thu, thu.contains("+50%"));

        String sun = NexogramChatStatsMath.formatWeekdaySummary(wd, 6);
        assertTrue("Expected Вс in: " + sun, sun.contains("Вс"));
        assertTrue("Expected -40% vs average in: " + sun, sun.contains("-40%"));
    }

    @Test
    public void monthSummary_includesFullMonthCountShareAndMomDelta() {
        String[] labels = new String[]{"2026-09", "2026-10", "2026-11"};
        int[] counts = new int[]{500, 600, 450};

        String oct = NexogramChatStatsMath.formatMonthSummary(labels, counts, 1);
        assertTrue("Expected Октябрь 2026 in: " + oct, oct.contains("Октябрь 2026"));
        assertTrue("Expected 600 in: " + oct, oct.contains("600"));
        assertTrue("Expected % share in: " + oct, oct.contains("38.7%"));
        assertTrue("Expected +20% MoM in: " + oct, oct.contains("+20%"));

        String nov = NexogramChatStatsMath.formatMonthSummary(labels, counts, 2);
        assertTrue("Expected Ноябрь 2026 in: " + nov, nov.contains("Ноябрь 2026"));
        assertTrue("Expected -25% MoM in: " + nov, nov.contains("-25%"));
    }

    @Test
    public void emptyData_doesNotDivideByZeroOrThrow() {
        int[] zeros = new int[7];
        float[] pcts = NexogramChatStatsMath.buildPercentages(zeros);
        for (float p : pcts) assertEquals(0f, p, 0.001f);
        assertTrue(NexogramChatStatsMath.formatWeekdaySummary(zeros, 0).contains("0%"));
        assertEquals("", NexogramChatStatsMath.formatMonthSummary(new String[0], new int[0], 0));
    }

    @Test
    public void historyLimit_isExpandedTo200k() {
        assertEquals(200_000, NexogramChatStatsMath.MAX_HISTORY_LIMIT);
    }

    @Test
    public void dayParts_classifyHoursAndFormatSummary() {
        assertEquals(3, NexogramChatStatsMath.classifyDayPart(0));
        assertEquals(3, NexogramChatStatsMath.classifyDayPart(5));
        assertEquals(0, NexogramChatStatsMath.classifyDayPart(6));
        assertEquals(0, NexogramChatStatsMath.classifyDayPart(11));
        assertEquals(1, NexogramChatStatsMath.classifyDayPart(12));
        assertEquals(1, NexogramChatStatsMath.classifyDayPart(17));
        assertEquals(2, NexogramChatStatsMath.classifyDayPart(18));
        assertEquals(2, NexogramChatStatsMath.classifyDayPart(23));

        int[] parts = new int[]{100, 250, 450, 200};
        String summary = NexogramChatStatsMath.formatDayPartSummary(parts);
        assertTrue("Expected Вечер in: " + summary, summary.contains("Вечер"));
        assertTrue("Expected 45% in: " + summary, summary.contains("45%"));
    }

    @Test
    public void extractEmojis_countsUnicodeAndCompositeEmojis() {
        List<String> list = NexogramChatStatsMath.extractEmojis("Привет 😂😂 как дела? ❤️🔥👍");
        assertEquals(5, list.size());
        assertEquals("😂", list.get(0));
        assertEquals("😂", list.get(1));
        assertTrue(list.contains("🔥"));
        assertTrue(list.contains("👍"));
    }

    @Test
    public void initiatorSummary_showsLeaderAndPercent() {
        String s = NexogramChatStatsMath.formatInitiatorSummary(30, 70, "Алиса");
        assertTrue("Expected Алиса in: " + s, s.contains("Алиса"));
        assertTrue("Expected 70% in: " + s, s.contains("70%"));
        String tie = NexogramChatStatsMath.formatInitiatorSummary(0, 0, "Алиса");
        assertEquals("Нет данных", tie);
    }

    @Test
    public void engagementAndAvgLength_formatReadableInsights() {
        assertEquals("42.5 сообщ./день", NexogramChatStatsMath.formatEngagementRate(10, 425));
        assertEquals("0 сообщ./день", NexogramChatStatsMath.formatEngagementRate(0, 100));

        String cmp = NexogramChatStatsMath.formatAvgCharsComparison(5000L, 100, 2500L, 100, "Иван");
        assertTrue("Expected Вы in: " + cmp, cmp.contains("Вы"));
        assertTrue("Expected 50 in: " + cmp, cmp.contains("50"));
        assertTrue("Expected 25 in: " + cmp, cmp.contains("25"));
    }

    @Test
    public void onlineSummary_describesGhostAlwaysOnlineAndNormalModes() {
        assertEquals("Режим призрака", NexogramOnlineStatusPolicy.formatOnlineSummary(true, true, false));
        assertEquals("Вечный онлайн", NexogramOnlineStatusPolicy.formatOnlineSummary(false, true, true));
        assertEquals("Скрытый онлайн", NexogramOnlineStatusPolicy.formatOnlineSummary(false, false, false));
        assertEquals("Обычный статус", NexogramOnlineStatusPolicy.formatOnlineSummary(false, true, false));
    }

    @Test
    public void replySpeedAndNightOwl_formatInsightsCorrectly() {
        String faster = NexogramChatStatsMath.formatReplySpeedComparison(45L, 180L, "Оля");
        assertTrue("Expected Вы быстрее in: " + faster, faster.contains("Вы"));
        assertTrue("Expected 4x in: " + faster, faster.contains("4.0×"));

        String peerFaster = NexogramChatStatsMath.formatReplySpeedComparison(300L, 60L, "Оля");
        assertTrue("Expected Оля in: " + peerFaster, peerFaster.contains("Оля"));

        assertEquals("Сова · 30%", NexogramChatStatsMath.formatNightOwlScore(300, 1000));
        assertEquals("Дневной режим · 5%", NexogramChatStatsMath.formatNightOwlScore(50, 1000));
        assertEquals("Нет данных", NexogramChatStatsMath.formatNightOwlScore(0, 0));
    }

    @Test
    public void replySpeedTie_handlesEqualMediansWithoutFake1xMultiplier() {
        assertEquals("Одинаковая скорость ответа", NexogramChatStatsMath.formatReplySpeedComparison(60L, 60L, "Оля"));
    }

    @Test
    public void emojiExtractor_preservesSkinToneModifiers() {
        List<String> list = NexogramChatStatsMath.extractEmojis("Супер 👍🏽 и 🔥");
        assertEquals(2, list.size());
        assertEquals("👍🏽", list.get(0));
        assertEquals("🔥", list.get(1));
    }

    @Test
    public void statusThrottle_deduplicatesIdenticalStateWithinInterval() {
        long t0 = 1_000_000L;
        assertFalse(NexogramOnlineStatusPolicy.shouldSendStatusUpdate(t0, t0 + 5_000L, false, false, 30_000L));
        assertTrue(NexogramOnlineStatusPolicy.shouldSendStatusUpdate(t0, t0 + 5_000L, true, false, 30_000L));
        assertTrue(NexogramOnlineStatusPolicy.shouldSendStatusUpdate(t0, t0 + 35_000L, false, false, 30_000L));
    }

    @Test
    public void keepaliveWakeupAndAck_preventFakeOnlineWhileSocketPaused() {
        assertTrue(NexogramOnlineStatusPolicy.shouldWakeNetworkForKeepalive(true, false));
        assertFalse(NexogramOnlineStatusPolicy.shouldWakeNetworkForKeepalive(false, false));
        assertFalse(NexogramOnlineStatusPolicy.shouldWakeNetworkForKeepalive(true, true));

        assertTrue(NexogramOnlineStatusPolicy.shouldRecordOnlineAck(false, false));
        assertFalse(NexogramOnlineStatusPolicy.shouldRecordOnlineAck(true, false));
        assertFalse(NexogramOnlineStatusPolicy.shouldRecordOnlineAck(false, true));

        long now = 1_800_000_000_000L;
        assertEquals("подтверждено", NexogramOnlineStatusPolicy.formatKeepaliveDeliveryStatus(now - 10_000L, now, 60_000L));
        assertEquals("ожидание сети", NexogramOnlineStatusPolicy.formatKeepaliveDeliveryStatus(now - 90_000L, now, 60_000L));
        assertEquals("подключение...", NexogramOnlineStatusPolicy.formatKeepaliveDeliveryStatus(0L, now, 60_000L));
    }

    @Test
    public void scheduledOnline_computesNext4amAndValidatesDuration() {
        java.util.TimeZone utc = java.util.TimeZone.getTimeZone("UTC");
        java.util.Calendar cal = java.util.Calendar.getInstance(utc);
        cal.set(2026, java.util.Calendar.DECEMBER, 27, 23, 30, 0);
        cal.set(java.util.Calendar.MILLISECOND, 0);
        long nightMs = cal.getTimeInMillis();

        // At 23:30, next 04:00 must be Dec 28 04:00 UTC
        long next4am = NexogramScheduledOnlineLogic.computeNextOccurrenceSec(4, 0, nightMs, utc);
        cal.set(2026, java.util.Calendar.DECEMBER, 28, 4, 0, 0);
        assertEquals(cal.getTimeInMillis() / 1000L, next4am);

        // Validation
        assertNull(NexogramScheduledOnlineLogic.validate(next4am, nightMs / 1000L, 300));
        assertNotNull(NexogramScheduledOnlineLogic.validate(nightMs / 1000L - 5, nightMs / 1000L, 300));
        assertNotNull(NexogramScheduledOnlineLogic.validate(next4am, nightMs / 1000L, 5));

        // Summary formatting
        String summary = NexogramScheduledOnlineLogic.formatTaskSummary(next4am, 300, "pending", "Ночной вход", utc);
        assertTrue(summary.contains("28.12 04:00"));
        assertTrue(summary.contains("5 мин"));
        assertTrue(summary.contains("Ожидает"));
        assertTrue(summary.contains("Ночной вход"));
    }

    @Test
    public void perChatGhost_blocksReadAndTypingOnlyForSelectedDialog() {
        assertTrue(NexogramOnlineStatusPolicy.shouldSendReadForDialog(true, false));
        assertFalse(NexogramOnlineStatusPolicy.shouldSendReadForDialog(true, true));
        assertFalse(NexogramOnlineStatusPolicy.shouldSendReadForDialog(false, false));

        assertTrue(NexogramOnlineStatusPolicy.shouldSendTypingForDialog(true, false));
        assertFalse(NexogramOnlineStatusPolicy.shouldSendTypingForDialog(true, true));
        assertFalse(NexogramOnlineStatusPolicy.shouldSendTypingForDialog(false, true));
    }
}
