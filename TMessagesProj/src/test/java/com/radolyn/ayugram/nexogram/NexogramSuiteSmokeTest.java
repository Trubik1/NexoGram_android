package com.radolyn.ayugram.nexogram;

import org.junit.Test;

import java.util.List;

import static org.junit.Assert.*;

/**
 * Cross-module pure-JVM smoke test tying together online policy, chat stats,
 * wrapped slides, collectible formatting, dictation, and scheduled gifts.
 */
public class NexogramSuiteSmokeTest {

    @Test
    public void fullPureJvmPipeline_producesConsistentOutputs() {
        assertEquals("Вечный онлайн", NexogramOnlineStatusPolicy.formatOnlineSummary(false, true, true));

        List<NexogramWrappedSlideBuilder.SlideMeta> slides = NexogramWrappedSlideBuilder.buildOrder(
                true, true, true, true, true, true, true, true
        );
        assertEquals("1 / 10", NexogramWrappedSlideBuilder.formatSlideCounter(0, slides.size()));
        assertEquals(200_000, NexogramChatStatsMath.MAX_HISTORY_LIMIT);

        assertTrue(NexogramCollectibleCardFormatter.isValidFragmentUrl("https://fragment.com/username/nexogram"));
        assertEquals(4, NexogramDictationTextLogic.countWords(
                NexogramDictationTextLogic.normalizeTranscriptWhitespace("  Тест   диктовки  в   чате ")
        ));
        assertTrue(NexogramScheduledGiftLogic.isReadyToTrigger(1000L, 2000L));
        assertTrue(NexogramWrappedSlideBuilder.isLightSlide(NexogramWrappedSlideBuilder.KIND_OUTRO));
        assertEquals("Одинаковая скорость ответа", NexogramChatStatsMath.formatReplySpeedComparison(30L, 30L, "Тест"));
        assertTrue(NexogramOnlineStatusPolicy.shouldSendStatusUpdate(0L, 1000L, false, false, 30_000L));
    }
}
