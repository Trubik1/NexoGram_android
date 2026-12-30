package com.radolyn.ayugram.nexogram;

import org.junit.Test;
import static org.junit.Assert.*;

public class NexogramVoiceGramMathTest {
    @Test public void clampsSpeedAndTrimBounds() {
        assertEquals(0.5f, NexogramVoiceGramMath.clampSpeed(0.1f), 0.0001f);
        assertEquals(2.0f, NexogramVoiceGramMath.clampSpeed(5.0f), 0.0001f);
        assertEquals(1.0f, NexogramVoiceGramMath.clampSpeed(Float.NaN), 0.0001f);
        assertEquals(9, NexogramVoiceGramMath.clampStartSec(50, 10, 30));
        assertEquals(11, NexogramVoiceGramMath.clampEndSec(10, 5, 30));
        assertEquals(30, NexogramVoiceGramMath.clampEndSec(10, 99, 30));
    }

    @Test public void computesDurationAndTimeFormatting() {
        assertEquals(15, NexogramVoiceGramMath.outputDurationSec(10, 40, 2.0f));
        assertEquals(40, NexogramVoiceGramMath.outputDurationSec(0, 20, 0.5f));
        assertEquals(1, NexogramVoiceGramMath.outputDurationSec(5, 5, 2.0f));
        assertEquals("0:07", NexogramVoiceGramMath.formatTime(7));
        assertEquals("2:05", NexogramVoiceGramMath.formatTime(125));
    }

    @Test public void buildsNormalizedWaveformPeaks() {
        byte[] pcm = new byte[200];
        // Set a peak near the end
        pcm[180] = (byte) 0xFF;
        pcm[181] = (byte) 0x3F;
        byte[] peaks = NexogramVoiceGramMath.buildWaveformFromPcm16(pcm, 20);
        assertEquals(20, peaks.length);
        assertEquals(31, peaks[18]);
        assertTrue(peaks[0] >= 1 && peaks[0] <= 31);
    }
}
