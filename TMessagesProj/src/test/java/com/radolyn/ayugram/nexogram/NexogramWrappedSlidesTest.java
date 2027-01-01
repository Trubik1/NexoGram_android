package com.radolyn.ayugram.nexogram;

import org.junit.Test;

import java.util.List;

import static org.junit.Assert.*;

/**
 * TDD unit tests for the Year-in-Review ("Итоги") swipeable chat summary slides
 * (Yandex Music / Spotify Wrapped style).
 */
public class NexogramWrappedSlidesTest {

    @Test
    public void buildSlides_producesOrderedStorySlidesWithCorrectTitles() {
        List<NexogramWrappedSlideBuilder.SlideMeta> slides = NexogramWrappedSlideBuilder.buildOrder(
                true,  // hasReplyTimes
                true,  // hasMedia
                true,  // hasMonthly
                true,  // hasMyPhrases
                true,  // hasOtherPhrases
                true,  // hasTopWords
                true   // hasLongest
        );
        assertEquals(9, slides.size());
        assertEquals(NexogramWrappedSlideBuilder.KIND_INTRO, slides.get(0).kind);
        assertEquals(NexogramWrappedSlideBuilder.KIND_BALANCE, slides.get(1).kind);
        assertEquals(NexogramWrappedSlideBuilder.KIND_REPLIES, slides.get(2).kind);
        assertEquals(NexogramWrappedSlideBuilder.KIND_STREAK, slides.get(3).kind);
        assertEquals(NexogramWrappedSlideBuilder.KIND_HOURS, slides.get(4).kind);
        assertEquals(NexogramWrappedSlideBuilder.KIND_WEEKDAYS, slides.get(5).kind);
        assertEquals(NexogramWrappedSlideBuilder.KIND_MONTHS, slides.get(6).kind);
        assertEquals(NexogramWrappedSlideBuilder.KIND_TOP, slides.get(7).kind);
        assertEquals(NexogramWrappedSlideBuilder.KIND_OUTRO, slides.get(8).kind);
    }

    @Test
    public void buildSlides_skipsEmptyOptionalSlides() {
        List<NexogramWrappedSlideBuilder.SlideMeta> slides = NexogramWrappedSlideBuilder.buildOrder(
                false, false, false, false, false, false, false
        );
        // Always keeps: Intro, Balance, Streak, Hours, Weekdays, Outro
        assertEquals(6, slides.size());
        assertEquals(NexogramWrappedSlideBuilder.KIND_INTRO, slides.get(0).kind);
        assertEquals(NexogramWrappedSlideBuilder.KIND_OUTRO, slides.get(slides.size() - 1).kind);
    }

    @Test
    public void tapZone_movesPrevCenterOrNext() {
        // Left 30% -> previous (-1)
        assertEquals(-1, NexogramWrappedSlideBuilder.resolveTapAction(0.10f));
        assertEquals(-1, NexogramWrappedSlideBuilder.resolveTapAction(0.29f));
        // Middle/right -> next (+1)
        assertEquals(1, NexogramWrappedSlideBuilder.resolveTapAction(0.35f));
        assertEquals(1, NexogramWrappedSlideBuilder.resolveTapAction(0.95f));
    }

    @Test
    public void clampIndex_staysWithinBounds() {
        assertEquals(0, NexogramWrappedSlideBuilder.clampIndex(-2, 6));
        assertEquals(0, NexogramWrappedSlideBuilder.clampIndex(0, 6));
        assertEquals(5, NexogramWrappedSlideBuilder.clampIndex(5, 6));
        assertEquals(5, NexogramWrappedSlideBuilder.clampIndex(9, 6));
        assertEquals(0, NexogramWrappedSlideBuilder.clampIndex(0, 0));
    }

    @Test
    public void personalityBadge_describesChatStyle() {
        // High night share -> Night owls
        assertTrue(NexogramWrappedSlideBuilder.describePace(300, 1000, 60).contains("Ночн"));
        // High streak -> Unstoppable
        assertTrue(NexogramWrappedSlideBuilder.describePace(50, 1000, 45).contains("Серия"));
        // Default -> Active chat
        assertFalse(NexogramWrappedSlideBuilder.describePace(20, 500, 3).isEmpty());
    }

    @Test
    public void buildSlides_withStyleEnabled_includesStyleSlideAfterReplies() {
        List<NexogramWrappedSlideBuilder.SlideMeta> slides = NexogramWrappedSlideBuilder.buildOrder(
                true,  // hasReplyTimes
                true,  // hasStyle
                true,  // hasMedia
                true,  // hasMonthly
                true,  // hasMyPhrases
                true,  // hasOtherPhrases
                true,  // hasTopWords
                true   // hasLongest
        );
        assertEquals(10, slides.size());
        assertEquals(NexogramWrappedSlideBuilder.KIND_REPLIES, slides.get(2).kind);
        assertEquals(NexogramWrappedSlideBuilder.KIND_STYLE, slides.get(3).kind);
        assertEquals(NexogramWrappedSlideBuilder.KIND_STREAK, slides.get(4).kind);
    }

    @Test
    public void slideProgressAndLabel_formatCorrectly() {
        assertEquals("1 / 10", NexogramWrappedSlideBuilder.formatSlideCounter(0, 10));
        assertEquals("10 / 10", NexogramWrappedSlideBuilder.formatSlideCounter(15, 10));
        assertEquals("0 / 0", NexogramWrappedSlideBuilder.formatSlideCounter(0, 0));

        assertEquals(0.5f, NexogramWrappedSlideBuilder.computeSlideProgress(4, 10), 0.001f);
        assertEquals(1.0f, NexogramWrappedSlideBuilder.computeSlideProgress(9, 10), 0.001f);
        assertEquals(0.0f, NexogramWrappedSlideBuilder.computeSlideProgress(0, 0), 0.001f);
    }

    @Test
    public void slideThemeTone_marksLightSlidesCorrectly() {
        assertTrue(NexogramWrappedSlideBuilder.isLightSlide(NexogramWrappedSlideBuilder.KIND_TOP));
        assertTrue(NexogramWrappedSlideBuilder.isLightSlide(NexogramWrappedSlideBuilder.KIND_OUTRO));
        assertFalse(NexogramWrappedSlideBuilder.isLightSlide(NexogramWrappedSlideBuilder.KIND_INTRO));
        assertFalse(NexogramWrappedSlideBuilder.isLightSlide(NexogramWrappedSlideBuilder.KIND_STREAK));
    }
    @Test public void allPosterInksMeetContrastAgainstEveryLayer() {
        for (int kind = 0; kind <= NexogramWrappedSlideBuilder.KIND_STYLE; kind++) {
            for (int ink = 3; ink <= 4; ink++) {
                for (int layer = 0; layer < 3; layer++) {
                    assertTrue(NexogramDesign.contrast(NexogramWrappedSlideBuilder.tone(kind, ink),
                            NexogramWrappedSlideBuilder.tone(kind, layer)) >= 4.5);
                }
            }
        }
    }

    @Test public void swipeCursorAndMetricBoundaries() {
        assertEquals(.5f, NexogramWrappedSlideBuilder.scrollProgress(1, .5f, 4), .001f);
        assertEquals(1f, NexogramWrappedSlideBuilder.scrollProgress(3, .5f, 4), .001f);
        assertEquals(0f, NexogramWrappedSlideBuilder.scrollProgress(0, .5f, 1), .001f);
        assertEquals(1, NexogramWrappedSlideBuilder.peak(new int[]{1, 8, 8}));
        assertEquals("59 с", NexogramWrappedSlideBuilder.duration(59));
        assertEquals("1 мин", NexogramWrappedSlideBuilder.duration(60));
        assertEquals("1 ч", NexogramWrappedSlideBuilder.duration(3600));
        assertEquals("1 дн", NexogramWrappedSlideBuilder.duration(86400));
    }

    @Test public void chartHeightAndScrubbingStayInBounds() {
        assertArrayEquals(new float[]{0f, .5f, 1f, 1f},
                NexogramWrappedSlideBuilder.heights(new int[]{0,5,10,10}), .0001f);
        assertArrayEquals(new float[]{0f, 0f}, NexogramWrappedSlideBuilder.heights(new int[]{0,-1}), 0f);
        assertEquals(0,NexogramWrappedSlideBuilder.heights(new int[0]).length);
        assertEquals(0,NexogramWrappedSlideBuilder.pageAt(-.1f, 6));
        assertEquals(2,NexogramWrappedSlideBuilder.pageAt(.5f, 5));
        assertEquals(5,NexogramWrappedSlideBuilder.pageAt(1.2f, 6));
        assertEquals(0,NexogramWrappedSlideBuilder.pageAt(.75f, 1));
    }

    @Test public void russianNounsFollowDisplayedNumbers() {
        assertEquals("сообщение", NexogramWrappedSlideBuilder.messages(21));
        assertEquals("сообщения", NexogramWrappedSlideBuilder.messages(102));
        assertEquals("сообщений", NexogramWrappedSlideBuilder.messages(112));
        assertEquals("сообщений", NexogramWrappedSlideBuilder.messages(0));
        assertEquals("день", NexogramWrappedSlideBuilder.days(101));
        assertEquals("дня", NexogramWrappedSlideBuilder.days(24));
        assertEquals("дней", NexogramWrappedSlideBuilder.days(11));
    }

    @Test public void safeExportNeverUsesTheOriginalTitleOrQuotes() {
        assertEquals("Наш чат", NexogramWrappedSlideBuilder.chatTitle("Секретное имя", true));
        assertEquals("Вечерний чат", NexogramWrappedSlideBuilder.chatTitle(" Вечерний\nчат ", false));
        assertEquals("Наш чат", NexogramWrappedSlideBuilder.chatTitle(null, false));
        String text = NexogramWrappedSlideBuilder.safeSummary(231, 18, 12, 4);
        assertTrue(text.contains("231 сообщение"));
        assertTrue(text.contains("12 дней"));
        assertTrue(text.contains("4 дня"));
    }

    @Test public void wrapsAtWordBoundariesWithoutBreakingSurrogates() {
        assertEquals(6, NexogramWrappedSlideBuilder.breakAt("Первый второй третий", 9));
        assertEquals(3, NexogramWrappedSlideBuilder.breakAt("abc🔥def", 4));
        assertEquals(2, NexogramWrappedSlideBuilder.breakAt("🔥", 1));
        assertEquals(0, NexogramWrappedSlideBuilder.breakAt("", 3));
    }
}
