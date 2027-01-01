package com.radolyn.ayugram.nexogram;

import org.junit.Test;
import java.util.concurrent.atomic.AtomicInteger;
import static org.junit.Assert.*;

public class NexogramSuppressedRequestTest {
    @Test public void suppressingReadDoesNotSignalSuccessOrLosePendingTaskCleanup() {
        AtomicInteger completed = new AtomicInteger();
        NexogramSuppressedRequest.complete((response, error) -> {
            assertNull(response);
            assertNotNull(error);
            assertEquals(-2000, error.code);
            assertEquals("NEXOGRAM_SUPPRESSED", error.text);
            completed.incrementAndGet();
        }, (response, error, time) -> fail("Completed twice"));
        assertEquals(1, completed.get());
    }

    @Test public void timestampAndFireAndForgetAreSupported() {
        AtomicInteger completed = new AtomicInteger();
        NexogramSuppressedRequest.complete(null, (response, error, time) -> {
            assertNull(response);
            assertNotNull(error);
            assertEquals(-2000, error.code);
            assertEquals(0, time);
            completed.incrementAndGet();
        });
        assertEquals(1, completed.get());
        NexogramSuppressedRequest.complete(null, null);
    }
}
