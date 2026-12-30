package org.telegram.ui;

import org.junit.Test;

import static org.junit.Assert.*;
import static org.telegram.ui.MainTabOrder.*;

public class MainTabOrderTest {
    @Test public void newsAndSettingsHaveAnUnambiguousDestination() {
        assertEquals(0, positionOf(INDEX_NEWS, true, false));
        assertEquals(1, positionOf(INDEX_CHATS, true, false));
        assertEquals(2, positionOf(INDEX_SETTINGS, true, false));
        assertEquals(3, positionOf(INDEX_PROFILE, true, false));
        assertEquals(-1, positionOf(INDEX_CONTACTS, true, false));
        assertEquals(-1, positionOf(INDEX_CALLS, true, false));
        assertEquals(-1, positionOf(INDEX_FEED, true, false));
    }

    @Test public void everyPageHasExactlyOneTabForEveryLayout() {
        for (boolean news : new boolean[]{true, false}) {
            for (boolean calls : new boolean[]{true, false}) {
                int[] targets = new int[COUNT];
                for (int tab = INDEX_CHATS; tab <= INDEX_FEED; tab++) {
                    int position = positionOf(tab, news, calls);
                    if (position != -1) targets[position]++;
                }
                assertArrayEquals(new int[]{1, 1, 1, 1}, targets);
                assertEquals(2, positionOf(calls ? INDEX_CALLS : INDEX_SETTINGS, news, calls));
                assertEquals(-1, positionOf(999, news, calls));
            }
        }
    }

    @Test public void rapidReversalBeforeFirstFrameRetargetsTheSpring() {
        assertTrue(needsMotion(true, 0, 80, 160, 240, 0, 80));
        assertTrue(needsMotion(true, 30, 120, 160, 240, 80, 160));
        assertFalse(needsMotion(true, 30, 120, 160, 240, 160, 240));
    }

    @Test public void swipingInEitherDirectionStretchesTheLeadingEdgeWithoutLosingWidth() {
        for (int step = 0; step <= 100; step++) {
            float t = step / 100f;
            float left = gestureEdge(0, 80, t, false);
            float right = gestureEdge(80, 160, t, true);
            assertTrue(right - left >= 79.99f);
            assertEquals(160 - right, gestureEdge(80, 0, t, false), .001f);
            assertEquals(160 - left, gestureEdge(160, 80, t, true), .001f);
        }
        assertEquals(0, gestureEdge(0, 80, -.02f, true), .001f);
        assertEquals(80, gestureEdge(0, 80, 1.02f, false), .001f);
    }

    @Test public void springReversalsKeepThePillVisibleAndInsideTheBar() {
        assertEquals(44, visibleWidth(52, 48, 80, 320, 44), .001f);
        assertEquals(30, visibleWidth(52, 52, 30, 320, 44), .001f);
        assertEquals(20, visibleWidth(52, 52, 80, 20, 44), .001f);
        assertEquals(120, visibleWidth(68, 188, 80, 320, 44), .001f);
        assertEquals(320, visibleWidth(-40, 350, 80, 320, 44), .001f);
    }

    @Test public void allDistinctPairsSlideAndRepeatedSelectionStaysStill() {
        for (int from = 0; from < COUNT; from++) {
            for (int to = 0; to < COUNT; to++) {
                assertEquals(from != to, needsMotion(false, from * 80, from * 80 + 80, 0, 0, to * 80, to * 80 + 80));
            }
        }
        assertFalse(needsMotion(false, .1f, 79.9f, 0, 0, 0, 80));
        assertTrue(needsMotion(false, 0, 80, 0, 0, 0, 120));
    }
}
