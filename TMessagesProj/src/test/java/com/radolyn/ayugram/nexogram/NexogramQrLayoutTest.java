package com.radolyn.ayugram.nexogram;

import org.junit.Test;
import static org.junit.Assert.*;

public class NexogramQrLayoutTest {
    @Test public void tileCountRespondsToRealWidthAndFontScale() {
        assertEquals(2, NexogramQrLayout.columns(260, 1, false));
        assertEquals(3, NexogramQrLayout.columns(324, 1, false));
        assertEquals(2, NexogramQrLayout.columns(324, 1.5f, false));
        assertEquals(5, NexogramQrLayout.columns(860, 1, false));
        assertEquals(3, NexogramQrLayout.columns(860, 1, true));
        assertEquals(2, NexogramQrLayout.columns(300, 1.25f, true));
    }

    @Test public void shortViewportsPrioritizeSearchAndResults() {
        assertTrue(NexogramQrLayout.compact(310, 1));
        assertTrue(NexogramQrLayout.compact(465, 1.5f));
        assertFalse(NexogramQrLayout.compact(610, 1));
    }

    @Test public void aGiftWithoutAPatternNeverInheritsAnotherGiftSymbol() {
        assertTrue(NexogramQrLayout.needsPlaceholder(true, false));
        assertFalse(NexogramQrLayout.needsPlaceholder(false, false));
        assertFalse(NexogramQrLayout.needsPlaceholder(true, true));
    }
}
