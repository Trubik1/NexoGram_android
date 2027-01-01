package com.radolyn.ayugram.nexogram;

import org.junit.Test;
import static org.junit.Assert.*;

public class NexogramRoundVideoFlashTest {

    @Test public void normalizesColorAndMatchesPresets() {
        assertEquals(NexogramRoundVideoFlash.DEFAULT_COLOR, NexogramRoundVideoFlash.normalizeColor(0));
        assertEquals(0xFFFFD6E7, NexogramRoundVideoFlash.normalizeColor(0x00FFD6E7));
        assertEquals(8, NexogramRoundVideoFlash.presetCount());
        assertEquals(0, NexogramRoundVideoFlash.indexOf(NexogramRoundVideoFlash.DEFAULT_COLOR));
        assertEquals(3, NexogramRoundVideoFlash.indexOf(0x00FFD6E7));
        assertEquals(-1, NexogramRoundVideoFlash.indexOf(0xFF123456));
        assertEquals("#123456", NexogramRoundVideoFlash.displayName(0x123456));
        assertEquals("Лаванда", NexogramRoundVideoFlash.displayName(0xFFE7DAFF));
    }

    @Test public void sliderGradientIsTranslucentAndBrightensTop() {
        int base = 0xFF8040C0;
        int top = NexogramRoundVideoFlash.sliderTopColor(base);
        int bottom = NexogramRoundVideoFlash.sliderBottomColor(base);
        assertEquals(0xF5, (top >>> 24) & 0xFF);
        assertEquals(0xF5, (bottom >>> 24) & 0xFF);
        assertTrue(((top >> 16) & 0xFF) > ((bottom >> 16) & 0xFF));
        assertTrue(((top >> 8) & 0xFF) > ((bottom >> 8) & 0xFF));
        assertTrue((top & 0xFF) > (bottom & 0xFF));
    }

    @Test public void computesCenteredSquareCropAndClampsDuration() {
        NexogramRoundVideoFlash.SquareCrop landscape = NexogramRoundVideoFlash.computeCenterSquareCrop(1920, 1080);
        assertEquals(1080f / 1920f, landscape.cropPw, 0.0001f);
        assertEquals(1f, landscape.cropPh, 0.0001f);

        NexogramRoundVideoFlash.SquareCrop portrait = NexogramRoundVideoFlash.computeCenterSquareCrop(1080, 1920);
        assertEquals(1f, portrait.cropPw, 0.0001f);
        assertEquals(1080f / 1920f, portrait.cropPh, 0.0001f);

        NexogramRoundVideoFlash.SquareCrop square = NexogramRoundVideoFlash.computeCenterSquareCrop(720, 720);
        assertEquals(1f, square.cropPw, 0.0001f);
        assertEquals(1f, square.cropPh, 0.0001f);

        assertEquals(60_000L, NexogramRoundVideoFlash.clampRoundDurationMs(125_000L));
        assertEquals(12_500L, NexogramRoundVideoFlash.clampRoundDurationMs(12_500L));
        assertEquals(60_000L, NexogramRoundVideoFlash.clampRoundDurationMs(0L));
    }
}
