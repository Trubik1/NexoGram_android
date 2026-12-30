package com.radolyn.ayugram.nexogram;

import com.google.zxing.BinaryBitmap;
import com.google.zxing.RGBLuminanceSource;
import com.google.zxing.common.BitMatrix;
import com.google.zxing.common.HybridBinarizer;
import com.google.zxing.qrcode.QRCodeReader;
import com.google.zxing.qrcode.decoder.Decoder;
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel;
import com.google.zxing.qrcode.encoder.ByteMatrix;
import com.google.zxing.qrcode.encoder.Encoder;

import org.junit.Test;
import static org.junit.Assert.assertEquals;

public class NexogramQrScanTest {
    @Test public void cameraDetectorFindsHighDensityCodesEvenWithPaleBackdrops() throws Exception {
        // Decoding an already located matrix does not exercise adaptive thresholding or finder detection.
        for (String link : new String[]{"https://t.me/nexogram", "https://t.me/+eF8sW9iOQEU0NjJi"}) {
            ByteMatrix original = Encoder.encode(link, ErrorCorrectionLevel.H).getMatrix();
            int size = original.getWidth();
            int hole = Math.round(size / 4.65f);
            if (hole % 2 != size % 2) hole++;
            int start = (size - hole) / 2;
            for (int color : new int[]{0xff887171, 0xff0075f1, 0xffffffff, 0xffe6ff99}) {
                int ink = NexogramQrColorLogic.scanInk(color);
                int cell = 720 / size;
                int side = 816;
                int margin = 64;
                int[] pixels = new int[side * side];
                java.util.Arrays.fill(pixels, 0xffffffff);
                for (int row = 0; row < side - 2 * margin; row++) {
                    int y = row * (size * cell + 32) / 720 / cell;
                    if (y >= size) break;
                    for (int col = 0; col < side - 2 * margin; col++) {
                        int x = col * (size * cell + 32) / 720 / cell;
                        if (x >= size) break;
                        boolean center = x >= start && x < start + hole && y >= start && y < start + hole;
                        if (center || original.get(x, y) == 1) {
                            pixels[(row + margin) * side + col + margin] = center ? 0xff215fc7 : ink;
                        }
                    }
                }
                BinaryBitmap image = new BinaryBitmap(new HybridBinarizer(new RGBLuminanceSource(side, side, pixels)));
                assertEquals(link, new QRCodeReader().decode(image).getText());
            }
        }
    }

    @Test public void decodesWithTheWholeLogoAreaObscured() throws Exception {
        for (String link : new String[]{"https://t.me/nexogram", "https://t.me/+eF8sW9iOQEU0NjJi",
                "https://t.me/contact/AAAbbC12__34567-LmNopqrSTUvwxyz0123456789",
                "https://t.me/contact/AAAbbC12__34567-LmNopqrSTUvwxyz0123456789abcdefghijkLMNOPQRSTUVWXYZ0123456789"}) {
            ByteMatrix original = Encoder.encode(link, ErrorCorrectionLevel.H).getMatrix();
            int size = original.getWidth();
            // Same centre exclusion as TelegramQRCodeWriter, conservatively including the white moat.
            int hole = Math.round(size / 4.65f);
            if (hole % 2 != size % 2) hole++;
            int start = (size - hole) / 2;
            for (int mask = 0; mask < 3; mask++) {
                BitMatrix matrix = new BitMatrix(size);
                for (int y = 0; y < size; y++) {
                    for (int x = 0; x < size; x++) {
                        boolean inLogo = x >= start && x < start + hole && y >= start && y < start + hole;
                        boolean dark = inLogo ? mask == 1 || mask == 2 && (x + y) % 2 == 0 : original.get(x, y) == 1;
                        if (dark) matrix.set(x, y);
                    }
                }
                assertEquals(link, new Decoder().decode(matrix).getText());
            }
        }
    }
}
