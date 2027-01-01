package com.radolyn.ayugram.nexogram;

import android.content.SharedPreferences;

import com.radolyn.ayugram.nexogram.NexogramRoundVideoShape.RoundVideoShape;

import org.junit.Test;
import org.telegram.utils.roundvideo.RoundVideoShapes;

import java.lang.reflect.Proxy;
import java.util.Arrays;

import static com.radolyn.ayugram.nexogram.NexogramRoundVideoShape.*;
import static com.radolyn.ayugram.nexogram.NexogramRoundVideoShape.RoundVideoShape.*;
import static org.junit.Assert.*;

public class NexogramRoundVideoShapeTest {
    @Test public void telegramIdsAreNotPickerPositions() {
        assertEquals(4, RoundVideoShape.values().length);
        assertSame(CIRCLE, normalize(0));
        assertSame(HEART, normalize(1));
        assertSame(HEXAGON, normalize(2));
        assertSame(SQUIRCLE, normalize(3));
        for (RoundVideoShape shape : RoundVideoShape.values()) assertSame(shape, normalize(shape.id));
        for (int bad : new int[]{Integer.MIN_VALUE, -1, 4, 99, Integer.MAX_VALUE}) {
            assertSame(CIRCLE, normalize(bad));
        }
    }

    @Test public void allProfilesAreDistinctClockwiseAndBounded() {
        float cx = -17.25f, cy = 59.5f, r = 83.75f;
        for (RoundVideoShape shape : RoundVideoShape.values()) {
            float[] p = contour(shape, cx, cy, r);
            assertEquals(2 * RoundVideoShapes.SAMPLES, p.length);
            float left = cx, right = cx, top = cy, bottom = cy;
            double twiceArea = 0;
            for (int i = 0; i < p.length; i += 2) {
                int next = (i + 2) % p.length;
                float x = p[i] - cx, y = p[i + 1] - cy;
                double length = Math.hypot(x, y);
                assertTrue(shape.name(), length > r * .35 && length <= r + .001);
                double cross = x * (p[next + 1] - cy) - y * (p[next] - cx);
                assertTrue(shape.name(), cross > 0);
                twiceArea += cross;
                left = Math.min(left, p[i]);
                right = Math.max(right, p[i]);
                top = Math.min(top, p[i + 1]);
                bottom = Math.max(bottom, p[i + 1]);
            }
            assertTrue(shape.name(), twiceArea / 2 > r * r);
            assertTrue(right - left > 1.3f * r && bottom - top > 1.3f * r);
            assertEquals(cx - left, right - cx, .01f);
            for (RoundVideoShape other : RoundVideoShape.values()) {
                if (shape != other) assertFalse(Arrays.equals(p, contour(other, cx, cy, r)));
            }
        }
    }

    @Test public void nativeProfilesMatchPreviewForEveryRay() {
        for (RoundVideoShape shape : RoundVideoShape.values()) {
            float[] expected = new float[2 * SAMPLES];
            float[] weights = new float[RoundVideoShapes.COUNT];
            weights[shape.id] = 1;
            RoundVideoShapes.contour(weights, 40, -3, 150, expected);
            assertArrayEquals(expected, contour(shape, 40, -3, 75), .0001f);
        }
        float[] circle = contour(CIRCLE, 19, 50, 37);
        for (int i = 0; i < circle.length; i += 2) {
            assertEquals(37, Math.hypot(circle[i] - 19, circle[i + 1] - 50), .0001);
        }
        float[] heart = radii(HEART);
        assertTrue(heart[SAMPLES * 3 / 4] < heart[SAMPLES / 4]);
        assertTrue(radii(SQUIRCLE)[SAMPLES / 8] > radii(SQUIRCLE)[0]);
    }

    @Test public void invalidGeometryCannotLeakIntoCanvas() {
        for (float r : new float[]{0, -1, Float.NaN, Float.POSITIVE_INFINITY, Float.MAX_VALUE}) {
            assertEquals(0, contour(HEART, 0, 0, r).length);
        }
        assertEquals(0, contour(HEXAGON, Float.NaN, 0, 4).length);
        assertEquals(0, contour(SQUIRCLE, 0, Float.NEGATIVE_INFINITY, 4).length);
        assertArrayEquals(contour(CIRCLE, 0, 0, 1), contour(null, 0, 0, 1), 0);
    }

    @Test public void interruptedMorphRestartsAtVisibleContourAndNeverMutatesTelegramProfiles() {
        float[] from = radii(CIRCLE), target = radii(HEART), display = new float[SAMPLES];
        interpolate(from, HEART, Float.NaN, display);
        assertArrayEquals(from, display, 0);
        interpolate(from, HEART, .4f, display);
        for (int i = 0; i < SAMPLES; i++) {
            assertEquals(from[i] * .6f + target[i] * .4f, display[i], .00001f);
        }
        float[] restart = display.clone();
        interpolate(restart, HEXAGON, -1f, display);
        assertArrayEquals(restart, display, 0);
        interpolate(restart, HEXAGON, 2f, display);
        assertArrayEquals(radii(HEXAGON), display, 0);
        target[0] = -1;
        assertTrue(radii(HEART)[0] > 0);
    }

    @Test public void defaultIsReadOnlyAndNeverOverwritesAnExistingShape() {
        Store fresh = new Store();
        assertEquals(RoundVideoShapes.CIRCLE, recordingId(fresh.prefs, false));
        assertNull(fresh.value);
        assertEquals(0, fresh.applied);
        fresh.value = RoundVideoShapes.HEART;
        assertEquals(RoundVideoShapes.HEART, recordingId(fresh.prefs, false));
        assertEquals(RoundVideoShapes.CIRCLE, recordingId(fresh.prefs, true));
        assertEquals(RoundVideoShapes.HEART, fresh.value);
        assertEquals(0, fresh.applied);
    }

    @Test public void recorderAndSettingsShareOneKeyAndPlainSessionsPreserveIt() {
        Store store = new Store();
        assertSame(CIRCLE, read(store.prefs));
        assertEquals("vm_last_shape", KEY);
        for (RoundVideoShape shape : RoundVideoShape.values()) {
            save(store.prefs, shape.id);
            assertSame(shape, read(store.prefs));
            assertEquals(0, recordingId(store.prefs, true));
            assertEquals(shape.id, recordingId(store.prefs, false));
            assertEquals(shape.id, store.value);
        }
        assertEquals(4, store.applied);
        save(store.prefs, 1000);
        assertEquals(0, store.value);
        store.value = "bad type";
        assertSame(CIRCLE, read(store.prefs));
        assertEquals("bad type", store.value);
        assertSame(CIRCLE, read(null));
    }

    /** Implements only the three preference operations used by this class on a plain JVM. */
    private static final class Store {
        Object value;
        int applied;
        final SharedPreferences.Editor editor = (SharedPreferences.Editor) Proxy.newProxyInstance(
                getClass().getClassLoader(), new Class<?>[]{SharedPreferences.Editor.class},
                (self, method, args) -> {
                    if ("putInt".equals(method.getName())) {
                        assertEquals(KEY, args[0]);
                        value = args[1];
                        return self;
                    }
                    if ("apply".equals(method.getName())) {
                        ++applied;
                        return null;
                    }
                    throw new AssertionError(method);
                });
        final SharedPreferences prefs = (SharedPreferences) Proxy.newProxyInstance(
                getClass().getClassLoader(), new Class<?>[]{SharedPreferences.class},
                (self, method, args) -> {
                    if ("edit".equals(method.getName())) return editor;
                    if ("getInt".equals(method.getName())) {
                        assertEquals(KEY, args[0]);
                        if (value == null) return args[1];
                        return (int) value;
                    }
                    throw new AssertionError(method);
                });
    }
}
