package com.radolyn.ayugram.nexogram;

import com.google.zxing.WriterException;
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel;
import com.google.zxing.qrcode.encoder.ByteMatrix;
import com.google.zxing.qrcode.encoder.Encoder;

/** Integer-aligned modules with a four-module quiet zone inside the white panel. */
final class NexogramThemeQr {
    static final int WIDTH = 900, MARGIN = 48;
    private final ByteMatrix modules;
    final int ink, start, step;

    interface Module {
        void draw(int x, int y, int size);
    }

    NexogramThemeQr(String link, int accent) {
        try {
            modules = Encoder.encode(link, ErrorCorrectionLevel.M).getMatrix();
        } catch (WriterException error) {
            throw new IllegalArgumentException(error);
        }
        step = (WIDTH - 2 * MARGIN) / (modules.getWidth() + 8);
        start = (WIDTH - modules.getWidth() * step) / 2;
        ink = NexogramDesign.readable(accent, 0xffffffff, 7);
    }

    void draw(Module module) {
        for (int y = 0; y < modules.getHeight(); y++) {
            for (int x = 0; x < modules.getWidth(); x++) {
                if (modules.get(x, y) == 1) module.draw(start + x * step, start + y * step, step);
            }
        }
    }
}
