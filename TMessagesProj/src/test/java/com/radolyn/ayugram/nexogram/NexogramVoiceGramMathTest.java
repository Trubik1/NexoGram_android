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

    @Test public void packsAbsoluteTelegramBitOffsetsAcrossByteBoundaries() {
        byte[] packed = NexogramVoiceGramMath.packWaveform(new byte[]{1,2,3,4,5,6,7,8});
        assertEquals(63, packed.length);
        assertArrayEquals(new byte[]{0x41, 0x0c, 0x52, (byte) 0xcc, 0x41},
                java.util.Arrays.copyOf(packed, 5));
        for (int i = 5; i < packed.length; i++) assertEquals(0, packed[i]);
    }

    @Test public void hundredBarsRoundTripInLowBitFirstOrderAndLeaveFourPaddingBits() {
        byte[] bars = new byte[100];
        for (int i = 0; i < bars.length; i++) bars[i] = (byte) ((i * 13 + 5) & 31);
        bars[99] = 31;
        byte[] packed = NexogramVoiceGramMath.packWaveform(bars);
        assertEquals(63, packed.length);
        assertEquals(15, packed[62] & 255);
        for (int i = 0; i < 100; i++) {
            int value = 0;
            for (int bit = 0; bit < 5; bit++) {
                int pos = 5 * i + bit;
                value |= ((packed[pos / 8] >> (pos % 8)) & 1) << bit;
            }
            assertEquals("bar " + i, bars[i], value);
        }
    }

    @Test public void packsSilenceAndClampsInvalidOrExtraBars() {
        assertArrayEquals(new byte[63], NexogramVoiceGramMath.packWaveform(null));
        assertArrayEquals(new byte[63], NexogramVoiceGramMath.packWaveform(
                NexogramVoiceGramMath.buildWaveformFromPcm16(new byte[96], 100)));
        byte[] bars = new byte[101];
        java.util.Arrays.fill(bars, (byte) 100);
        bars[0] = -1;
        byte[] packed = NexogramVoiceGramMath.packWaveform(bars);
        assertEquals(0xe0, packed[0] & 255);
        for (int i = 1; i < 62; i++) assertEquals(255, packed[i] & 255);
        assertEquals(15, packed[62] & 255);
    }

    @Test public void detectsVeryShortPeaksBetweenFormerStridePositions() {
        byte[] pcm = new byte[100 * 1024 * 2];
        pcm[2 * (93 * 1024 + 7) + 1] = (byte) 0x80;
        assertEquals(31, NexogramVoiceGramMath.buildWaveformFromPcm16(pcm, 100)[93]);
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
