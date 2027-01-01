package com.radolyn.ayugram.nexogram;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class NexogramRoundFaceFxTest {

    @Test
    public void normalizeModeClampsInvalidValuesToOff() {
        assertEquals(NexogramRoundFaceFx.MODE_OFF, NexogramRoundFaceFx.normalizeMode(-5));
        assertEquals(NexogramRoundFaceFx.MODE_OFF, NexogramRoundFaceFx.normalizeMode(99));
        assertEquals(NexogramRoundFaceFx.MODE_PIXELATE, NexogramRoundFaceFx.normalizeMode(NexogramRoundFaceFx.MODE_PIXELATE));
        assertEquals(NexogramRoundFaceFx.MODE_BLUR, NexogramRoundFaceFx.normalizeMode(NexogramRoundFaceFx.MODE_BLUR));
        assertEquals(NexogramRoundFaceFx.MODE_SMOOTH, NexogramRoundFaceFx.normalizeMode(NexogramRoundFaceFx.MODE_SMOOTH));
        assertEquals(NexogramRoundFaceFx.MODE_BIG_FACE, NexogramRoundFaceFx.normalizeMode(NexogramRoundFaceFx.MODE_BIG_FACE));
        assertFalse(NexogramRoundFaceFx.isEnabled(NexogramRoundFaceFx.MODE_OFF));
        assertTrue(NexogramRoundFaceFx.isEnabled(NexogramRoundFaceFx.MODE_SMOOTH));
    }

    @Test
    public void boxToGlOvalFlipsYAndPadsRadius() {
        float[] out = new float[4];
        // Face at upper-right quarter of a 100x100 bitmap
        NexogramRoundFaceFx.boxToGlOval(50f, 10f, 30f, 40f, 100f, 100f, out);
        assertEquals(0.65f, out[0], 0.001f);
        // bitmap cy = (10 + 20) / 100 = 0.30 -> GL cy = 0.70
        assertEquals(0.70f, out[1], 0.001f);
        assertEquals(0.15f * 1.18f, out[2], 0.001f);
        assertEquals(0.20f * 1.24f, out[3], 0.001f);
    }

    @Test
    public void boxToGlOvalFallsBackOnInvalidDimensions() {
        float[] out = new float[4];
        NexogramRoundFaceFx.boxToGlOval(0f, 0f, 0f, 10f, 100f, 100f, out);
        assertEquals(NexogramRoundFaceFx.DEFAULT_CX, out[0], 0.0001f);
        assertEquals(NexogramRoundFaceFx.DEFAULT_CY, out[1], 0.0001f);
        assertEquals(NexogramRoundFaceFx.DEFAULT_RX, out[2], 0.0001f);
        assertEquals(NexogramRoundFaceFx.DEFAULT_RY, out[3], 0.0001f);
    }

    @Test
    public void trackerSmoothsAndHoldsThenRelaxes() {
        NexogramRoundFaceFx.FaceTracker tracker = new NexogramRoundFaceFx.FaceTracker();
        float[] out = new float[4];

        // Before detection: fallback oval
        assertFalse(tracker.sample(1000L, out));
        assertEquals(NexogramRoundFaceFx.DEFAULT_CX, out[0], 0.001f);

        // First detection snaps immediately
        tracker.updateDetection(0.30f, 0.60f, 0.20f, 0.25f, 1000L);
        assertTrue(tracker.sample(1100L, out));
        assertEquals(0.30f, out[0], 0.001f);
        assertEquals(0.60f, out[1], 0.001f);

        // Second detection smooths partway toward target
        tracker.updateDetection(0.50f, 0.60f, 0.20f, 0.25f, 1200L);
        assertTrue(tracker.sample(1250L, out));
        assertTrue(out[0] > 0.30f && out[0] < 0.50f);

        // Held within timeout
        assertTrue(tracker.sample(1200L + NexogramRoundFaceFx.HOLD_TIMEOUT_MS, out));

        // Expired after timeout: relaxes gently back toward center
        float beforeRelax = out[0];
        assertFalse(tracker.sample(1200L + NexogramRoundFaceFx.HOLD_TIMEOUT_MS + 100L, out));
        assertTrue(out[0] >= beforeRelax || Math.abs(out[0] - NexogramRoundFaceFx.DEFAULT_CX) < 0.01f);
    }

    @Test
    public void stripOrderContainsAllFiveUniqueModes() {
        assertEquals(NexogramRoundFaceFx.MODE_COUNT, NexogramRoundFaceFx.STRIP_ORDER.length);
        boolean[] seen = new boolean[NexogramRoundFaceFx.MODE_COUNT];
        for (int mode : NexogramRoundFaceFx.STRIP_ORDER) {
            assertEquals(mode, NexogramRoundFaceFx.normalizeMode(mode));
            assertFalse(seen[mode]);
            seen[mode] = true;
            assertFalse(NexogramRoundFaceFx.modeName(mode).isEmpty());
        }
    }

    @Test public void detectorRowsAreUprightAndRedAndBlueAreNotSwapped() {
        byte[] rgba = {(byte) 255, 0, 0, 0, 0, (byte) 255, 0, -1,
                       0, 0, (byte) 255, -1, 10, 20, 30, -1};
        int[] pixels = new int[4];
        NexogramRoundFaceFx.rgbaToArgb(rgba, 2, 2, pixels);
        org.junit.Assert.assertArrayEquals(new int[] {
                0xff0000ff, 0xff0a141e, 0xffff0000, 0xff00ff00
        }, pixels);
    }

    @Test public void textureBasisPreservesMirrorsRotationsAndTheSquareCrop() {
        float[] m = new float[16];
        m[0] = -1; m[5] = 1; m[12] = 1;
        float[] basis = new float[4];
        NexogramRoundFaceFx.textureBasis(m, .25f, 0, .75f, 0, .25f, 1, basis);
        org.junit.Assert.assertArrayEquals(new float[]{-.5f, 0, 0, 1}, basis, .0001f);
        m[0] = 0; m[5] = 0; m[1] = -1; m[4] = 1;
        NexogramRoundFaceFx.textureBasis(m, 0, 0, 1, 0, 0, 1, basis);
        org.junit.Assert.assertArrayEquals(new float[]{0, -1, 1, 0}, basis, .0001f);
        NexogramRoundFaceFx.textureBasis(m, 0, 1, 0, 0, 1, 1, basis);
        org.junit.Assert.assertArrayEquals(new float[]{-1, 0, 0, -1}, basis, .0001f);
    }

    @Test public void noBoxNoEffectAndReacquisitionDoesNotSlideAcrossTheImage() {
        assertFalse(NexogramRoundFaceFx.validBox(0, 0, Float.NaN, 20, 192));
        assertFalse(NexogramRoundFaceFx.validBox(-80, -60, 50, 50, 192));
        assertFalse(NexogramRoundFaceFx.validBox(188, 190, 50, 50, 192));
        assertTrue(NexogramRoundFaceFx.validBox(-5, 65, 50, 55, 192));
        NexogramRoundFaceFx.FaceTracker a = new NexogramRoundFaceFx.FaceTracker();
        NexogramRoundFaceFx.FaceTracker b = new NexogramRoundFaceFx.FaceTracker();
        float[] out = new float[4];
        a.updateDetection(.2f, .4f, .2f, .25f, 0);
        assertFalse(b.sample(100, out));
        assertFalse(a.sample(1000, out));
        a.updateDetection(.82f, .7f, .2f, .25f, 1100);
        assertTrue(a.sample(1110, out));
        assertEquals(.82f, out[0], .001f);
        a.updateDetection(.3f, .8f, .2f, .25f, 1000);
        assertTrue(a.sample(1111, out));
        assertEquals(.82f, out[0], .001f);
        a.reset();
        assertFalse(a.sample(1112, out));
    }
}
