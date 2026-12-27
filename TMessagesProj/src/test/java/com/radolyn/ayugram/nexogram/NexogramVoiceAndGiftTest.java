package com.radolyn.ayugram.nexogram;

import org.junit.Test;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import static org.junit.Assert.*;

/**
 * TDD unit tests written BEFORE implementing:
 * 1) TG 13.3 Live Dictation text formatting & language helpers
 * 2) Scheduled Star Gift payload (with custom/premium emoji entities), validation & dry-run safety
 */
public class NexogramVoiceAndGiftTest {

    // --- 1. Dictation (TG 13.3) ---

    @Test
    public void paragraphSplitting_splitsOnlyWhenLongerThan300CharsAndEnabled() {
        String shortText = "Привет, как дела? Всё отлично.";
        assertEquals(shortText, NexogramDictationTextLogic.formatParagraphs(shortText, true));
        assertEquals(shortText, NexogramDictationTextLogic.formatParagraphs(shortText, false));

        String longText =
                "Сегодня мы долго обсуждали обновление клиента и проверили все основные экраны на телефоне. " +
                "Всё работает быстро, но нужно поправить оформление панели диктовки чтобы она не перекрывала кнопки. " +
                "После этого мы добавим удобный таймер прямо внутрь стандартного окна отправки подарков в чате. " +
                "Там важно сохранить поддержку текста, премиум эмодзи и анонимного режима без лишних меню. " +
                "А перед реальной отправкой мы обязательно проверим форму через тестовый запрос без списания звёзд.";
        assertTrue(longText.length() > 300);

        String unchanged = NexogramDictationTextLogic.formatParagraphs(longText, false);
        assertFalse(unchanged.contains("\n\n"));

        String split = NexogramDictationTextLogic.formatParagraphs(longText, true);
        assertTrue("Expected paragraph break in: " + split, split.contains("\n\n"));
    }

    @Test
    public void deltaHighlightSplit_marksOnlyNewTrailingPhrase() {
        int[] range = NexogramDictationTextLogic.computeNewTailRange("Привет, как дела", "Привет, как дела сегодня");
        assertEquals(16, range[0]);
        assertEquals(24, range[1]);

        int[] empty = NexogramDictationTextLogic.computeNewTailRange("Привет", "Привет");
        assertEquals(6, empty[0]);
        assertEquals(6, empty[1]);

        int[] fullNew = NexogramDictationTextLogic.computeNewTailRange("", "Привет");
        assertEquals(0, fullNew[0]);
        assertEquals(6, fullNew[1]);
    }

    @Test
    public void languageLabels_returnExpectedRussianNames() {
        assertEquals("Автоопределение", NexogramDictationTextLogic.getLanguageLabel("auto"));
        assertEquals("Русский", NexogramDictationTextLogic.getLanguageLabel("ru"));
        assertEquals("Английский", NexogramDictationTextLogic.getLanguageLabel("en"));
        assertEquals("Украинский", NexogramDictationTextLogic.getLanguageLabel("uk"));
        assertEquals("Белорусский", NexogramDictationTextLogic.getLanguageLabel("be"));
    }

    // --- 2. Scheduled Star Gifts (timer + anonymous + premium emoji + dry-run) ---

    @Test
    public void giftValidation_rejectsInvalidGiftOrPastTime() {
        long now = 1_800_000_000_000L;
        assertNotNull(NexogramScheduledGiftLogic.validate(0L, 123L, now + 60_000L, now));
        assertNotNull(NexogramScheduledGiftLogic.validate(55L, 0L, now + 60_000L, now));
        assertNotNull(NexogramScheduledGiftLogic.validate(55L, 123L, now - 5_000L, now));
        assertNull(NexogramScheduledGiftLogic.validate(55L, 123L, now + 60_000L, now));
    }

    @Test
    public void giftEmojiEntities_roundtripPreservesCustomEmojiIdsAndOffsets() {
        List<NexogramScheduledGiftLogic.EmojiEntityRecord> orig = Arrays.asList(
                new NexogramScheduledGiftLogic.EmojiEntityRecord(0, 2, 5368324170671202286L),
                new NexogramScheduledGiftLogic.EmojiEntityRecord(10, 2, 5123456789012345678L)
        );
        String serialized = NexogramScheduledGiftLogic.serializeEntities(orig);
        List<NexogramScheduledGiftLogic.EmojiEntityRecord> parsed = NexogramScheduledGiftLogic.deserializeEntities(serialized);

        assertEquals(2, parsed.size());
        assertEquals(0, parsed.get(0).offset);
        assertEquals(2, parsed.get(0).length);
        assertEquals(5368324170671202286L, parsed.get(0).documentId);
        assertEquals(10, parsed.get(1).offset);
        assertEquals(2, parsed.get(1).length);
        assertEquals(5123456789012345678L, parsed.get(1).documentId);

        assertTrue(NexogramScheduledGiftLogic.deserializeEntities("").isEmpty());
        assertEquals("", NexogramScheduledGiftLogic.serializeEntities(Collections.emptyList()));
    }

    @Test
    public void giftSendMode_neverChargesDuringDryRun() {
        assertFalse(NexogramScheduledGiftLogic.shouldChargeStars(true));
        assertTrue(NexogramScheduledGiftLogic.shouldChargeStars(false));
    }

    @Test
    public void giftSummary_mentionsAnonymousAndEmojiCount() {
        String s = NexogramScheduledGiftLogic.formatDryRunSummary(50L, true, true, 2, "С днём рождения!");
        assertTrue(s.contains("50"));
        assertTrue(s.contains("Анонимно: да"));
        assertTrue(s.contains("Премиум-эмодзи: 2"));
        assertTrue(s.contains("звёзды НЕ списаны"));
    }

    @Test
    public void dictationAndGiftEdgeCases_handleEmptyAndUnknownValues() {
        assertEquals("", NexogramDictationTextLogic.formatParagraphs("", true));
        int[] shrunk = NexogramDictationTextLogic.computeNewTailRange("Привет мир", "Привет");
        assertEquals(6, shrunk[0]);
        assertEquals(6, shrunk[1]);

        assertFalse(NexogramDictationTextLogic.getLanguageLabel("unknown").isEmpty());
        assertNotNull(NexogramScheduledGiftLogic.validate(10L, 20L, 1_800_000_000_000L, 1_800_000_000_000L));
        assertTrue(NexogramScheduledGiftLogic.deserializeEntities("bad:record;1:2:notnum").isEmpty());
    }

    @Test
    public void dictationWhitespaceAndWordCount_normalizeCleanly() {
        assertEquals("Привет как дела", NexogramDictationTextLogic.normalizeTranscriptWhitespace("  Привет   как \n\t дела  "));
        assertEquals("", NexogramDictationTextLogic.normalizeTranscriptWhitespace("   "));
        assertEquals(3, NexogramDictationTextLogic.countWords("Привет, как дела?"));
        assertEquals(0, NexogramDictationTextLogic.countWords("   "));
    }

    @Test
    public void giftCountdownAndTrigger_computeRemainingCorrectly() {
        long now = 1_800_000_000_000L;
        assertFalse(NexogramScheduledGiftLogic.isReadyToTrigger(now + 10_000L, now));
        assertTrue(NexogramScheduledGiftLogic.isReadyToTrigger(now, now));
        assertTrue(NexogramScheduledGiftLogic.isReadyToTrigger(now - 1_000L, now));

        assertEquals("Готово к отправке", NexogramScheduledGiftLogic.formatScheduledCountdown(now - 500L, now));
        assertEquals("через 45 сек", NexogramScheduledGiftLogic.formatScheduledCountdown(now + 45_000L, now));
        assertEquals("через 12 мин", NexogramScheduledGiftLogic.formatScheduledCountdown(now + 12 * 60_000L, now));
        assertEquals("через 3 ч", NexogramScheduledGiftLogic.formatScheduledCountdown(now + 3 * 3600_000L, now));
    }

    @Test
    public void giftCountdownDaysAndCaptionLimit_handledCleanly() {
        long now = 1_800_000_000_000L;
        assertEquals("через 2 дн.", NexogramScheduledGiftLogic.formatScheduledCountdown(now + 48 * 3600_000L, now));
        StringBuilder longMsg = new StringBuilder();
        for (int i = 0; i < 260; i++) longMsg.append('a');
        assertNotNull(NexogramScheduledGiftLogic.validateCaptionLength(longMsg.toString()));
        assertNull(NexogramScheduledGiftLogic.validateCaptionLength("С днём рождения!"));
    }

    @Test
    public void dictationNormalize_stripsZeroWidthSpaces() {
        assertEquals("Привет мир", NexogramDictationTextLogic.normalizeTranscriptWhitespace("Привет\u200B  мир\uFEFF"));
    }

    @Test
    public void giftPresetsAndSummary_computeFutureTimestampsAndLabels() {
        long now = 1_800_000_000_000L;
        assertEquals(now + 10 * 60_000L, NexogramScheduledGiftLogic.computePresetMinutes(now, 10));
        assertEquals(now + 60 * 60_000L, NexogramScheduledGiftLogic.computePresetMinutes(now, 60));

        String line = NexogramScheduledGiftLogic.formatScheduleItemSummary(true, true, 2, "С праздником!", now + 30 * 60_000L, now);
        assertTrue(line.contains("через 30 мин"));
        assertTrue(line.contains("Анонимно"));
        assertTrue(line.contains("эмодзи: 2"));
    }

    @Test
    public void voiceRecordColor_resolvesThemeFallbackPresetsAndHexLabel() {
        assertEquals(0xFF3390EC, NexogramVoiceColorLogic.resolveVoiceAccent(0, 0xFF3390EC));
        assertEquals(0xFFA855F7, NexogramVoiceColorLogic.resolveVoiceAccent(0x00A855F7, 0xFF3390EC));

        assertEquals("По теме Telegram", NexogramVoiceColorLogic.formatVoiceColorLabel(0));
        assertEquals("Фиолетовый", NexogramVoiceColorLogic.formatVoiceColorLabel(NexogramVoiceColorLogic.COLOR_VIOLET));
        assertEquals("Свой (#7C3AED)", NexogramVoiceColorLogic.formatVoiceColorLabel(0xFF7C3AED));
    }
}
