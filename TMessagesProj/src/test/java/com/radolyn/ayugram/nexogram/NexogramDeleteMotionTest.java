package com.radolyn.ayugram.nexogram;

import java.util.HashSet;
import org.junit.Test;
import static org.junit.Assert.*;

public class NexogramDeleteMotionTest {
    @Test public void allStylesBeginAlignedAndEndInvisible() {
        NexogramDeleteMotion m = new NexogramDeleteMotion();
        HashSet<Integer> states = new HashSet<>();
        for (int id = 6; id <= 10; id++) {
            assertTrue(NexogramDeleteMotion.supports(id));
            assertTrue(NexogramDeleteMotion.duration(id) > 400);
            m.frame(id, 0, 7, 9, 360, 80, false);
            int i = 0;
            for (int row = 0; row <= 20; row++) {
                for (int col = 0; col <= 36; col++, i++) {
                    assertEquals(7 + col * 10, m.vertices[2*i], .001);
                    assertEquals(9 + row * 4, m.vertices[2*i+1], .001);
                    assertEquals(-1, m.colors[i]);
                }
            }
            m.frame(id, .5f, 0, 0, 180, 90, false);
            assertTrue(states.add(java.util.Arrays.hashCode(m.vertices)));
            m.frame(id, 1, 0, 0, 180, 90, false);
            assertEquals(0f, m.opacity, .00001);
        }
        assertFalse(NexogramDeleteMotion.supports(5));
        assertFalse(NexogramDeleteMotion.supports(11));
    }

    @Test public void progressMirrorsWithoutInvalidCoordinatesOrRisingOpacity() {
        NexogramDeleteMotion a = new NexogramDeleteMotion(), b = new NexogramDeleteMotion();
        for (int id = 6; id <= 10; id++) {
            float last = 1;
            for (int frame = 0; frame <= 50; frame++) {
                a.frame(id, frame / 50f, 0, 0, 48, 350, false);
                b.frame(id, frame / 50f, 0, 0, 48, 350, true);
                assertTrue(a.opacity >= 0 && a.opacity <= last);
                last = a.opacity;
                for (int i = 0; i < a.vertices.length; i+=2) {
                    int col = i / 2 % (NexogramDeleteMotion.COLS + 1);
                    int opposite = i + 2 * (NexogramDeleteMotion.COLS - 2 * col);
                    assertEquals(48, a.vertices[i] + b.vertices[opposite], .001);
                    if (frame == 0) assertEquals(a.vertices[i], b.vertices[i], .001);
                    assertTrue(Float.isFinite(a.vertices[i+1]));
                    assertEquals(a.vertices[i+1], b.vertices[opposite+1], .001);
                }
            }
        }
    }

    @Test public void everyEnabledStyleUsesTheSameSpeedAndClockInChatAndPreview() {
        int[] baseline = {0, 920, 780, 660, 740, 880, 540, 620, 690, 680, 490};
        for (int id = 1; id < baseline.length; id++) {
            int regular = NexogramDeleteMotion.duration(id, 100);
            assertEquals(baseline[id], regular);
            assertEquals(regular, NexogramDeleteMotion.duration(id, Integer.MAX_VALUE));
            assertEquals(regular, NexogramDeleteMotion.duration(id, 0));
            for (int speed : new int[]{75, 100, 125, 150}) {
                int ms = NexogramDeleteMotion.duration(id, speed);
                assertEquals(regular * 100f / speed, ms, .51);
                int loop = NexogramDeleteMotion.loopDuration(ms);
                assertEquals(0, NexogramDeleteMotion.previewTime(0f, ms), 0);
                assertEquals(0, NexogramDeleteMotion.previewTime(530f / loop, ms), .00001);
                assertEquals(.5, NexogramDeleteMotion.previewTime((530f + ms / 2f) / loop, ms), .00001);
                assertEquals(1, NexogramDeleteMotion.previewTime(1f, ms), 0);
            }
        }
        assertEquals(0, NexogramDeleteMotion.duration(0, 150));
        assertEquals(0, NexogramDeleteMotion.previewTime(1f, 0), 0);
        assertEquals(0, NexogramDeleteMotion.duration(-1, 100));
        assertEquals(0, NexogramDeleteMotion.duration(11, 100));
    }
}
