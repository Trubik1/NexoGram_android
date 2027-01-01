package com.radolyn.ayugram.nexogram;

import java.util.Locale;

/**
 * Pure math helpers for Nexogram "VoiceGram" (#1407):
 * trim clamping, speed clamping, output duration, and PCM peak normalization and Telegram waveform packing.
 */
public final class NexogramVoiceGramMath {

    public static final float MIN_SPEED = 0.5f;
    public static final float MAX_SPEED = 2.0f;

    private NexogramVoiceGramMath() {}

    public static float clampSpeed(float speed) {
        if (Float.isNaN(speed) || Float.isInfinite(speed)) return 1.0f;
        return Math.max(MIN_SPEED, Math.min(MAX_SPEED, speed));
    }

    public static int clampStartSec(int startSec, int endSec, int totalSec) {
        int maxTotal = Math.max(1, totalSec);
        int e = Math.max(1, Math.min(maxTotal, endSec));
        return Math.max(0, Math.min(e - 1, startSec));
    }

    public static int clampEndSec(int startSec, int endSec, int totalSec) {
        int maxTotal = Math.max(1, totalSec);
        int s = Math.max(0, Math.min(maxTotal - 1, startSec));
        return Math.max(s + 1, Math.min(maxTotal, endSec));
    }

    public static int outputDurationSec(int startSec, int endSec, float speed) {
        int trimLen = Math.max(1, endSec - startSec);
        float sp = clampSpeed(speed);
        return Math.max(1, Math.round(trimLen / sp));
    }

    public static String formatTime(int totalSec) {
        int s = Math.max(0, totalSec);
        int mins = s / 60;
        int rem = s % 60;
        return String.format(Locale.US, "%d:%02d", mins, rem);
    }

    public static final int WAVEFORM_BARS = 100;

    /** Same low-bit-first layout as set_bits in jni/audio.c. The last four bits stay zero. */
    public static byte[] packWaveform(byte[] peaks) {
        byte[] packed = new byte[(WAVEFORM_BARS * 5 + 7) / 8];
        if (peaks == null) return packed;
        for (int i = 0; i < Math.min(peaks.length, WAVEFORM_BARS); i++) {
            int value = Math.max(0, Math.min(31, peaks[i]));
            int bit = i * 5, index = bit >>> 3, shift = bit & 7;
            packed[index] |= (byte) (value << shift);
            if (shift > 3) packed[index + 1] |= (byte) (value >>> (8 - shift));
        }
        return packed;
    }

    /** Normalized peaks, one byte each. Pack only when constructing a voice document. */
    public static byte[] buildWaveformFromPcm16(byte[] pcmBytes, int sampleCount) {
        int bars = Math.max(1, Math.min(WAVEFORM_BARS, sampleCount));
        int totalSamples = pcmBytes == null ? 0 : pcmBytes.length / 2;
        byte[] peaks = new byte[bars];
        if (totalSamples > 0) {
            int maxAmp = 0;
            int[] raw = new int[bars];
            for (int i = 0; i < bars; i++) {
                int s0 = (int) ((long) i * totalSamples / bars);
                int s1 = Math.max(s0 + 1, (int) ((long) (i + 1) * totalSamples / bars));
                int peak = 0;
                for (int s = s0; s < s1 && s * 2 + 1 < pcmBytes.length; s++) {
                    short val = (short) ((pcmBytes[s * 2] & 0xFF) | (pcmBytes[s * 2 + 1] << 8));
                    int abs = val == Short.MIN_VALUE ? Short.MAX_VALUE : Math.abs(val);
                    if (abs > peak) peak = abs;
                }
                raw[i] = peak;
                if (peak > maxAmp) maxAmp = peak;
            }
            if (maxAmp == 0) return peaks;
            for (int i = 0; i < bars; i++) {
                peaks[i] = (byte) Math.min(31, Math.max(1, Math.round(raw[i] * 31f / maxAmp)));
            }
        }
        return peaks;
    }
}
