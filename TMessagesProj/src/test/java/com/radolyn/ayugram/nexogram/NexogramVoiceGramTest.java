package com.radolyn.ayugram.nexogram;

import org.junit.Test;
import org.telegram.messenger.MessageObject;
import org.telegram.tgnet.SerializedData;
import org.telegram.tgnet.TLRPC;

import static org.junit.Assert.*;

public class NexogramVoiceGramTest {
    @Test
    public void telegramReadsVoiceDurationAndAllWaveformBytes() {
        byte[] peaks = new byte[100];
        for (int i = 0; i < peaks.length; i++) peaks[i] = (byte) (i % 32);
        byte[] wave = NexogramVoiceGramMath.packWaveform(peaks);
        TLRPC.TL_document voice = NexogramVoiceGram.voiceDocument(1234, 2.7, wave);
        assertEquals("audio/ogg", voice.mime_type);
        assertEquals(1234, voice.size);
        assertEquals(1, voice.attributes.size());
        assertTrue(MessageObject.isVoiceDocument(voice));

        SerializedData output = new SerializedData();
        voice.attributes.get(0).serializeToStream(output);
        SerializedData input = new SerializedData(output.toByteArray());
        try {
            TLRPC.DocumentAttribute audio = TLRPC.DocumentAttribute.TLdeserialize(input, input.readInt32(true), true);
            assertTrue(audio instanceof TLRPC.TL_documentAttributeAudio);
            assertTrue(audio.voice);
            assertEquals(4 | 1024, audio.flags);
            assertEquals(3.0, audio.duration, 0.0);
            assertEquals(63, audio.waveform.length);
            assertArrayEquals(wave, audio.waveform);
        } finally {
            input.cleanup();
            output.cleanup();
        }
    }

    @Test
    public void fractionOfASecondDoesNotBecomeAZeroLengthVoiceMessage() {
        assertEquals(1.0, NexogramVoiceGram.voiceDocument(100, 0.08, new byte[63])
                .attributes.get(0).duration, 0.0);
    }
}
