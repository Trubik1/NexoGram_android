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
    public void allManualColorsKeepTheirHexAndScanContrast() {
        for (int r = 0; r <= 255; r += 17) {
            for (int g = 0; g <= 255; g += 17) {
                for (int b = 0; b <= 255; b += 17) {
                    int color = 0xff000000 | r << 16 | g << 8 | b;
                    int[] palette = NexogramQrColorLogic.fromArgb(color);
                    assertEquals(color, palette[0]);
                    assertTrue(NexogramDesign.contrast(palette[2], 0xffffffff) >= 7.0);
                }
            }
        }
    }

    @Test
    public void onlyInkIsDarkenedAndTheAdjustmentIsStable() {
        for (int ink : new int[]{0xff887171, 0xff0075f1, 0xffeeeeee, 0xffffffff, 0xff000000, 0xff052548}) {
            int fixed = NexogramQrColorLogic.scanInk(ink);
            assertTrue(NexogramDesign.contrast(fixed, 0xffffffff) >= 7.0);
            assertEquals(fixed, NexogramQrColorLogic.scanInk(fixed));
        }
        assertEquals(0xff052548, NexogramQrColorLogic.scanInk(0xff052548));
    }

    @Test
    public void hsvToRgb_handlesBoundaryHues() {
        assertEquals(0xFFFF0000, NexogramQrColorLogic.hsvToRgb(0f, 1f, 1f));
        assertEquals(0xFF00FF00, NexogramQrColorLogic.hsvToRgb(120f, 1f, 1f));
        assertEquals(0xFF0000FF, NexogramQrColorLogic.hsvToRgb(240f, 1f, 1f));
        assertEquals(0xFFFFFFFF, NexogramQrColorLogic.hsvToRgb(360f, 0f, 1f));
    }
}
