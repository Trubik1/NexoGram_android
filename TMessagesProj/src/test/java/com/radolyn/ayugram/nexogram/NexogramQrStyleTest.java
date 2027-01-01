package com.radolyn.ayugram.nexogram;

import org.junit.Test;
import java.util.HashSet;

import static org.junit.Assert.*;

public class NexogramQrStyleTest {
    @Test public void stableKeysRestoreEachOfTheSixLogos() {
        HashSet<String> keys = new HashSet<>();
        for (NexogramQrStyle logo : NexogramQrStyle.values()) {
            assertTrue(keys.add(logo.key));
            assertSame(logo, NexogramQrStyle.fromKey(logo.key));
            assertTrue(logo.frame(90) >= 0);
            assertTrue(logo.frame(90) < 90);
            assertEquals(0, logo.frame(1));
        }
        assertEquals(6, keys.size());
    }

    @Test public void missingOrOldSettingStillHasABrandMark() {
        assertSame(NexogramQrStyle.ORBIT, NexogramQrStyle.fromKey(null));
        assertSame(NexogramQrStyle.ORBIT, NexogramQrStyle.fromKey("broken"));
    }

    @Test public void logoStaysInTheReservedSquareAtEveryDensity() {
        for (int pixels = 1; pixels <= 600; pixels++) {
            float half = NexogramQrStyle.halfSize(pixels);
            assertTrue(half > 0 && half * 2 < pixels);
        }
        assertEquals(0f, NexogramQrStyle.halfSize(-1), 0);
    }
}
