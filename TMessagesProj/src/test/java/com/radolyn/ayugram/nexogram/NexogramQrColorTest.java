package com.radolyn.ayugram.nexogram;

import org.junit.Test;

import static org.junit.Assert.*;

/**
 * Unit tests for QR color wheel HSV palette generation.
 */
public class NexogramQrColorTest {

    @Test
    public void wheelPalette_producesOpaqueCenterEdgeAndQrColors() {
        int[] pal = NexogramQrColorLogic.computeWheelPalette(210f, 0.85f, 0.90f);
        assertEquals(3, pal.length);
        assertEquals(0xFF000000, pal[0] & 0xFF000000);
        assertEquals(0xFF000000, pal[1] & 0xFF000000);
        assertEquals(0xFF000000, pal[2] & 0xFF000000);
        assertNotEquals(pal[0], pal[1]);
    }

    @Test
    public void hsvToRgb_handlesBoundaryHues() {
        assertEquals(0xFFFF0000, NexogramQrColorLogic.hsvToRgb(0f, 1f, 1f));
        assertEquals(0xFF00FF00, NexogramQrColorLogic.hsvToRgb(120f, 1f, 1f));
        assertEquals(0xFF0000FF, NexogramQrColorLogic.hsvToRgb(240f, 1f, 1f));
        assertEquals(0xFFFFFFFF, NexogramQrColorLogic.hsvToRgb(360f, 0f, 1f));
    }
}
