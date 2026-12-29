package com.radolyn.ayugram.nexogram;

import org.junit.Test;
import static org.junit.Assert.*;

public class NexogramGhostMotionTest {
    @Test
    public void buttonAnnouncesCurrentMode() {
        assertEquals("Режим призрака включён", NexogramGhostMotion.description(true));
        assertEquals("Режим призрака выключен", NexogramGhostMotion.description(false));
    }

    @Test
    public void waveTravelsOutwardAndClearsFarCorner() {
        float previous = NexogramGhostMotion.radius(0, 900, 80);
        assertEquals(0f, previous, 0f);
        for (int i = 1; i <= 100; i++) {
            float radius = NexogramGhostMotion.radius(i / 100f, 900, 80);
            assertTrue(radius > previous);
            previous = radius;
        }
        assertEquals(980f, previous, 0.01f);
    }

    @Test
    public void waveFadesAtBothEnds() {
        assertEquals(0f, NexogramGhostMotion.opacity(0), 0f);
        assertEquals(1f, NexogramGhostMotion.opacity(0.5f), 0f);
        assertEquals(0.5f, NexogramGhostMotion.opacity(0.82f), 0.001f);
        assertEquals(0f, NexogramGhostMotion.opacity(1), 0f);
    }
}
