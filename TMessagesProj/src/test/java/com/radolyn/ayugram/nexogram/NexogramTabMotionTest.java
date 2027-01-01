package com.radolyn.ayugram.nexogram;

import org.junit.Test;
import static org.junit.Assert.*;

public class NexogramTabMotionTest {
    @Test public void durationIsBoundedAndSymmetricForDistantTabs() {
        assertEquals(0, NexogramTabMotion.duration(3, 3));
        assertEquals(220, NexogramTabMotion.duration(4, 3));
        assertEquals(NexogramTabMotion.duration(1, 8), NexogramTabMotion.duration(8, 1));
        assertTrue(NexogramTabMotion.duration(0, 4) > NexogramTabMotion.duration(1, 2));
        assertTrue(NexogramTabMotion.duration(0, 1000) <= 300);
    }

    @Test public void onlyTheLastFrameCommitsThePageAtEveryRefreshRate() {
        for (int frames : new int[]{1, 6, 12, 16, 24, 32, 60, 120, 144, 240}) {
            float last = 0;
            for (int i = 0; i < frames; i++) {
                float value = NexogramTabMotion.progress(i / (float) frames);
                assertTrue(value >= last && value < 1f);
                last = value;
            }
        }
        assertEquals(0f, NexogramTabMotion.progress(-.1f), 0);
        assertEquals(1f, NexogramTabMotion.progress(1f), 0);
        assertEquals(1f, NexogramTabMotion.progress(1.1f), 0);
        assertTrue(NexogramTabMotion.progress(.5f) > .5f);
        assertTrue(NexogramTabMotion.progress(.99999f) < 1f);
    }
}
