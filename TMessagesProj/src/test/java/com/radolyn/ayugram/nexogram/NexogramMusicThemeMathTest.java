package com.radolyn.ayugram.nexogram;

import org.junit.Test;
import static org.junit.Assert.*;

public class NexogramMusicThemeMathTest {
    @Test public void extractsVibrantHueOverNeutralBackground() {
        int[] pixels = {
                0xFF101010, 0xFF121212, 0xFF151515, 0xFFEAEAEA,
                0xFFD62839, 0xFFDC2F3F, 0xFFC92A37, 0xFFDF3344
        };
        int accent = NexogramMusicThemeMath.extractAccent(pixels, 0xFF215FC7);
        int r = (accent >>> 16) & 0xFF;
        int g = (accent >>> 8) & 0xFF;
        int b = accent & 0xFF;
        assertEquals(0xFF, accent >>> 24);
        assertTrue("Expected red-dominant accent, got " + NexogramDesign.hex(accent), r > g + 60 && r > b + 60);
    }

    @Test public void returnsFallbackOnEmptyOrTransparentInput() {
        assertEquals(0xFF215FC7, NexogramMusicThemeMath.extractAccent(null, 0xFF215FC7));
        assertEquals(0xFF215FC7, NexogramMusicThemeMath.extractAccent(new int[0], 0xFF215FC7));
        assertEquals(0xFF215FC7, NexogramMusicThemeMath.extractAccent(new int[]{0x00FF0000, 0x1000FF00}, 0xFF215FC7));
    }

    @Test public void balancesExtremeDarkAndBrightColorsForUi() {
        int lightened = NexogramMusicThemeMath.balanceForUi(0xFF020202);
        int darkened = NexogramMusicThemeMath.balanceForUi(0xFFFEFEFE);
        assertTrue((lightened & 0xFF) > 0x20);
        assertTrue((darkened & 0xFF) < 0xE0);
    }
}
