package com.radolyn.ayugram.nexogram;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;

/** Streaming PCM16 mono for Telegram's 48 kHz encoder. No file-sized PCM allocation. */
final class NexogramVoiceGramPcm {
    static final int RATE = 48_000;
    static final int FRAME_BYTES = 960 * 2;
    private static final long ONE = RATE * 1000L;
    private static final int PEAK_WINDOW = RATE / 200; // 5 ms, 400 bytes of peaks per second

    interface Sink {
        void write(ByteBuffer frame, int bytes) throws IOException;
    }

    private final Sink sink;
    private final int speedMillis;
    private final ByteBuffer frame = ByteBuffer.allocateDirect(FRAME_BYTES).order(ByteOrder.LITTLE_ENDIAN);
    private final ByteArrayOutputStream envelope = new ByteArrayOutputStream();
    private int sourceRate, previous, peak, window;
    private long phase, step, count;
    private boolean started, finished;

    NexogramVoiceGramPcm(float speed, Sink sink) {
        this.speedMillis = Math.round(NexogramVoiceGramMath.clampSpeed(speed) * 1000f);
        this.sink = sink;
    }

    /** First frame at or after a trim boundary, clamped to this decoder buffer. */
    static int boundary(long timeUs, long bufferUs, int rate, int frames) {
        if (timeUs <= bufferUs) return 0;
        long delta = timeUs - bufferUs;
        if (delta >= (frames * 1_000_000L + rate - 1) / rate) return frames;
        return (int) Math.min(frames, (delta * rate + 999_999L) / 1_000_000L);
    }

    void accept(ByteBuffer pcm, int rate, int channels, boolean floats,
                long bufferUs, long startUs, long endUs) throws IOException {
        if (finished || channels < 1 || channels > 64 || rate < 1) throw new IOException("Invalid PCM format");
        int stride = channels * (floats ? 4 : 2);
        int frames = pcm.remaining() / stride;
        int from = boundary(startUs, bufferUs, rate, frames);
        int end = boundary(endUs, bufferUs, rate, frames);
        if (end <= from) return;
        if (sourceRate != rate) {
            finishSegment();
            sourceRate = rate;
            step = (long) rate * speedMillis;
        }
        pcm.order(ByteOrder.LITTLE_ENDIAN);
        pcm.position(pcm.position() + from * stride);
        for (int i = from; i < end; i++) {
            int sum = 0;
            for (int c = 0; c < channels; c++) {
                if (floats) {
                    int sample = Math.round(pcm.getFloat() * 32768f);
                    sum += Math.max(Short.MIN_VALUE, Math.min(Short.MAX_VALUE, sample));
                } else {
                    sum += pcm.getShort();
                }
            }
            int current = sum / channels;
            if (!started) {
                emit(current);
                started = true;
                phase = step;
            } else {
                // Fractional position persists across codec buffers, even at 44.1 kHz.
                while (phase <= ONE) {
                    emit(previous + (int) ((current - previous) * phase / ONE));
                    phase += step;
                }
                phase -= ONE;
            }
            previous = current;
        }
    }

    private void finishSegment() throws IOException {
        while (started && phase < ONE) {
            emit(previous);
            phase += step;
        }
        started = false;
    }

    private void emit(int value) throws IOException {
        frame.putShort((short) value);
        count++;
        peak = Math.max(peak, Math.min(Short.MAX_VALUE, Math.abs(value)));
        if (++window == PEAK_WINDOW) storePeak();
        if (!frame.hasRemaining()) flushFrame();
    }

    private void storePeak() {
        envelope.write(peak);
        envelope.write(peak >>> 8);
        window = peak = 0;
    }

    private void flushFrame() throws IOException {
        int bytes = frame.position();
        frame.flip();
        sink.write(frame, bytes);
        frame.clear();
    }

    byte[] finish() throws IOException {
        if (finished || count == 0) throw new IOException("Empty audio range");
        finished = true;
        finishSegment();
        if (frame.position() != 0) flushFrame();
        if (window != 0) storePeak();
        return NexogramVoiceGramMath.packWaveform(NexogramVoiceGramMath.buildWaveformFromPcm16(
                envelope.toByteArray(), NexogramVoiceGramMath.WAVEFORM_BARS));
    }

    long samples() { return count; }
    double durationSeconds() { return count / (double) RATE; }
}
