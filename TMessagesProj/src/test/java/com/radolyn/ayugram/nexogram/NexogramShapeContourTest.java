package com.radolyn.ayugram.nexogram;

import org.junit.Test;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Arrays;
import java.util.HashSet;
import static org.junit.Assert.*;

public class NexogramShapeContourTest {
    @Test public void allBundledContoursAreClosedDistinctAndUsableAsBadges() throws Exception {
        Path raw = Paths.get("src/main/res/raw");
        if (!Files.isDirectory(raw)) raw = Paths.get("TMessagesProj").resolve(raw);
        HashSet<Integer> contours = new HashSet<>();
        for (NexogramDesign.Shape shape : NexogramDesign.Shape.values()) {
            if (shape == NexogramDesign.Shape.CIRCLE) continue;
            Path asset = raw.resolve("nexogram_me_shape_" + shape.key + ".json");
            float[] c = NexogramShapeContour.parse(new String(Files.readAllBytes(asset), java.nio.charset.StandardCharsets.UTF_8));
            assertEquals(0, c.length % 6);
            assertTrue(c.length >= 18);
            assertTrue(shape.key, contours.add(Arrays.hashCode(c)));
            for (float v : c) assertTrue(shape.key, v >= 0 && v <= 512);
            for (int axis = 0; axis < 2; axis++) {
                float min = 512, max = 0;
                for (int i = 4 + axis; i < c.length; i += 6) {
                    min = Math.min(min, c[i]);
                    max = Math.max(max, c[i]);
                }
                assertTrue(shape.key, max - min >= 320);
                assertEquals(shape.key, 256, (min + max) / 2, 1);
            }
        }
        assertEquals(NexogramDesign.Shape.values().length - 1, contours.size());
    }

    private static String contour(String handles, boolean closed) {
        return "{\"layers\":[{\"shapes\":[{\"it\":[{\"ks\":{\"k\":{\"c\":" + closed
                + ",\"v\":[[0,0],[10,20],[30,40]],\"i\":" + handles
                + ",\"o\":[[1,2],[3,4],[5,6]]}}}]}]}]}";
    }

    @Test public void incomingAndOutgoingHandlesAreRelativeToTheirOwnVertices() {
        float[] c = NexogramShapeContour.parse(contour("[[-1,0],[0,-2],[-3,0]]", true));
        assertArrayEquals(new float[]{1,2,10,18,10,20, 13,24,27,40,30,40, 35,46,-1,0,0,0}, c, 0f);
    }

    @Test public void openAndIncompletePathsAreRejected() {
        assertThrows(IllegalArgumentException.class,
                () -> NexogramShapeContour.parse(contour("[[0,0],[0,0],[0,0]]", false)));
        assertThrows(IllegalArgumentException.class, () -> NexogramShapeContour.parse(contour("[]", true)));
        assertThrows(IllegalArgumentException.class,
                () -> NexogramShapeContour.parse(contour("[[0,0],[0,0],[1e1000,0]]", true)));
    }
}
