package org.telegram.utils.recorder.audio;

import java.io.File;
import java.io.IOException;
import java.nio.ByteBuffer;

/** A private encoder for file conversion, independent of the microphone's ongoing recording session. */
public final class VoiceGramOpusEncoder implements AutoCloseable {
    private final AudioRecorderNative encoder;

    public VoiceGramOpusEncoder(File destination) throws IOException {
        encoder = AudioRecorderNative.create(destination, AudioCapture.SAMPLE_RATE, null, 0, 0);
        if (encoder == null) throw new IOException("Cannot open Ogg/Opus encoder");
    }

    public void write(ByteBuffer pcm, int bytes) throws IOException {
        if (!pcm.isDirect() || pcm.position() != 0 || bytes <= 0 || bytes > pcm.remaining()
                || bytes > AudioCapture.FRAME_BYTES || (bytes & 1) != 0) {
            throw new IOException("Expected one direct mono PCM16 frame");
        }
        if (encoder.writeFrame(pcm, bytes) == 0) throw new IOException("Opus encoding failed");
    }

    public void finish() throws IOException {
        // nFinish emits the final granule, including a partial frame, flushes Ogg and frees the handle.
        if (!encoder.finish()) throw new IOException("Cannot finalize Ogg/Opus");
    }

    @Override public void close() {
        encoder.recycle(); // no-op after finish, releases the handle on cancellation/error
    }
}
