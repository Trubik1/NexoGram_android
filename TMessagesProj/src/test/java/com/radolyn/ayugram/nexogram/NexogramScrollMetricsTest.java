package com.radolyn.ayugram.nexogram;

import org.junit.Test;
import static org.junit.Assert.*;

public class NexogramScrollMetricsTest {
    @Test public void hiddenWhenAllLinesFitOrLayoutIsEmpty() {
        assertEquals(0, NexogramScrollMetrics.length(100, 100, 100, 20));
        assertEquals(0, NexogramScrollMetrics.length(0, 60, 900, 20));
        assertEquals(0, NexogramScrollMetrics.length(70, 0, 0, 20));
    }

    @Test public void thumbNeverOverflowsTinyInputsOrLongHistories() {
        assertEquals(8, NexogramScrollMetrics.length(8, 40, Integer.MAX_VALUE, 12));
        assertEquals(24, NexogramScrollMetrics.length(400, 50, Integer.MAX_VALUE, 24));
        assertEquals(50, NexogramScrollMetrics.length(100, 50, 100, 12));
        assertEquals(0, NexogramScrollMetrics.position(80, 20, -8, 50, 100));
        assertEquals(30, NexogramScrollMetrics.position(80, 20, 25, 50, 100));
        assertEquals(60, NexogramScrollMetrics.position(80, 20, 1000, 50, 100));
    }

    @Test public void fadesOnlyAfterInteraction() {
        assertEquals(1f, NexogramScrollMetrics.opacity(20), 0);
        assertEquals(.5f, NexogramScrollMetrics.opacity(790), .001f);
        assertEquals(0f, NexogramScrollMetrics.opacity(920), 0);
    }
}
