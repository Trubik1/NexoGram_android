package com.radolyn.ayugram.nexogram;

import com.google.zxing.BinaryBitmap;
import com.google.zxing.RGBLuminanceSource;
import com.google.zxing.common.HybridBinarizer;
import com.google.zxing.qrcode.QRCodeReader;
import java.util.Arrays;
import org.junit.Test;
import static org.junit.Assert.*;
import static com.radolyn.ayugram.nexogram.NexogramDesign.*;

public class NexogramThemeQrTest {
    @Test public void qrSurvivesAlbumScalingAndLightAccent() throws Exception {
        NexogramDesign design = DEFAULT;
        for (int count = 0; count <= Slot.values().length; count++) {
            if (count > 0) design = design.withColor(Slot.values()[count - 1], 0xfffff8dd - count);
            String link = NexogramThemeShare.encode(design, Shape.CLOVER_8);
            NexogramThemeQr qr = new NexogramThemeQr(link, design.color(Slot.ACCENT, 0xff3858af));
            assertTrue(contrast(qr.ink, 0xffffffff) >= 7);
            assertTrue(qr.start - NexogramThemeQr.MARGIN >= 4 * qr.step);
            int size = NexogramThemeQr.WIDTH;
            int[] pixels = new int[size * size];
            Arrays.fill(pixels, 0xffffffff);
            qr.draw((x, y, step) -> {
                for (int j = y; j < y + step; j++) Arrays.fill(pixels, j * size + x, j * size + x + step, qr.ink);
            });
            int small = size / 3;
            int[] resized = new int[small * small];
            for (int y = 0; y < small; y++) {
                for (int x = 0; x < small; x++) resized[y * small + x] = pixels[y * 3 * size + x * 3];
            }
            BinaryBitmap image = new BinaryBitmap(new HybridBinarizer(new RGBLuminanceSource(small, small, resized)));
            String result = new QRCodeReader().decode(image).getText();
            assertEquals(link, result);
            assertEquals(design, NexogramThemeShare.decode(result).design);
        }
    }
}
