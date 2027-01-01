package com.radolyn.ayugram.nexogram;

import org.junit.Test;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.ArrayList;
import java.util.Arrays;

import static org.junit.Assert.*;

public class NexogramVoiceGramPcmTest {
    private final ByteArrayOutputStream out = new ByteArrayOutputStream();
    private final ArrayList<Integer> lengths = new ArrayList<>();

    private void write(ByteBuffer frame, int bytes) {
        assertTrue(frame.isDirect());
        assertEquals(0, frame.position());
        assertEquals(bytes, frame.remaining());
        lengths.add(bytes);
        while (frame.hasRemaining()) out.write(frame.get());
    }

    private static ByteBuffer samples(int... values) {
        ByteBuffer b = ByteBuffer.allocate(values.length * 2).order(ByteOrder.LITTLE_ENDIAN);
        for (int v : values) b.putShort((short) v);
        b.flip();
        return b;
    }

    @Test public void downmixesAndTrimsBothEdgesWithinOneDecodedChunk() throws IOException {
        NexogramVoiceGramPcm stream = new NexogramVoiceGramPcm(1f, this::write);
        ByteBuffer input = samples(999,999, 300,100, -500,100, 800,100);
        stream.accept(input, 48_000, 2, false, 1_000_000L, 1_000_020L, 1_000_062L);
        assertEquals(63, stream.finish().length);
        assertArrayEquals(samples(200, -200).array(), out.toByteArray());
        assertEquals(2, stream.samples());
    }

    @Test public void resamplingIsIndependentOfDecoderBufferBoundaries() throws IOException {
        byte[] source = new byte[44_100 * 2];
        new java.util.Random(73525).nextBytes(source);
        for (float speed : new float[]{.75f, 1f, 1.25f, 1.5f, 2f}) {
            out.reset();
            NexogramVoiceGramPcm whole = new NexogramVoiceGramPcm(speed, this::write);
            whole.accept(ByteBuffer.wrap(source), 44100, 1, false, 0, 0, 2_000_000L);
            byte[] wave = whole.finish();
            byte[] expected = out.toByteArray();
            assertEquals(Math.round(48_000 / speed), whole.samples());
            assertEquals(1d / speed, whole.durationSeconds(), .00003);
            out.reset();
            NexogramVoiceGramPcm sliced = new NexogramVoiceGramPcm(speed, this::write);
            for (int i = 0; i < source.length; i += 422) {
                sliced.accept(ByteBuffer.wrap(source, i, Math.min(422, source.length - i)),
                        44100, 1, false, 0, 0, 2_000_000L);
            }
            assertArrayEquals(wave, sliced.finish());
            assertArrayEquals(expected, out.toByteArray());
        }
    }

    @Test public void nativeSinkReceivesEveryWholeFrameAndTheExactTail() throws IOException {
        NexogramVoiceGramPcm stream = new NexogramVoiceGramPcm(1f, this::write);
        stream.accept(ByteBuffer.allocate(1920 * 2 + 22), 48000, 1, false, 0, 0, 500_000);
        assertArrayEquals(new byte[63], stream.finish());
        assertEquals(Arrays.asList(1920, 1920, 22), lengths);
        assertEquals(1931, stream.samples());
        assertThrows(IOException.class, stream::finish);
    }

    @Test public void floatPcmIsSaturatedAndInterpolatedForLowSampleRates() throws IOException {
        NexogramVoiceGramPcm stream = new NexogramVoiceGramPcm(1f, this::write);
        ByteBuffer input = ByteBuffer.allocate(8).order(ByteOrder.LITTLE_ENDIAN);
        input.putFloat(-2f).putFloat(2f);
        input.flip();
        stream.accept(input, 24_000, 1, true, 0, 0, 1_000_000L);
        stream.finish();
        assertArrayEquals(samples(-32768, -1, 32767, 32767).array(), out.toByteArray());
    }

    @Test public void emptyRangesAndNativeFailuresNeverProduceAVoiceNote() throws IOException {
        NexogramVoiceGramPcm empty = new NexogramVoiceGramPcm(1f, this::write);
        empty.accept(samples(1, 2), 48000, 1, false, 0, 1_000_000, 2_000_000);
        assertThrows(IOException.class, empty::finish);
        NexogramVoiceGramPcm broken = new NexogramVoiceGramPcm(1f, (pcm, length) -> {
            throw new IOException("native write failed");
        });
        broken.accept(samples(10, 20), 48000, 1, false, 0, 0, 200_000);
        assertThrows(IOException.class, broken::finish);
    }
}
