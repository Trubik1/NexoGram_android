package org.telegram.utils.recorder.round;

import android.graphics.Bitmap;
import android.graphics.PointF;
import android.opengl.GLES20;
import android.opengl.GLES30;
import android.os.Build;
import android.os.Handler;
import android.os.HandlerThread;
import android.os.SystemClock;
import android.util.Log;
import android.util.SparseArray;

import com.google.android.gms.vision.Frame;
import com.google.android.gms.vision.face.Face;
import com.google.android.gms.vision.face.FaceDetector;
import com.radolyn.ayugram.nexogram.NexogramRoundFaceFx;

import org.telegram.messenger.ApplicationLoader;
import org.telegram.messenger.BuildVars;

import java.nio.ByteBuffer;
import java.nio.FloatBuffer;

/**
 * Detect each camera's upright square crop, before shape / packing / PiP. Apply the result when
 * sampling that same camera, never on a completed framebuffer. Local UVs work for all destinations.
 * Only the GL thread touches GL names and frame snapshots. Detection runs on one worker.
 */
final class NexogramFaceMaskRenderer {
    private static final String TAG = "NexogramFaceFx";
    private static final int DETECT_SIZE = 192;
    private static final int BYTE_COUNT = DETECT_SIZE * DETECT_SIZE * 4;
    private static final long DETECT_INTERVAL_MS = 83L;

    // The local axes may be rotated, mirrored and cropped in OES space. All lookups, including
    // mosaic centres and the bulge, use the actual matrix of the draw, not a front-camera flag.
    static final String SHADER =
            "uniform int uFxMode;\n" +
            "uniform vec4 uFxFace;\n" +
            "uniform vec4 uFxBasis;\n" +
            "vec3 fxTap(vec2 uv, vec2 q, vec2 delta) {\n" +
            "    vec2 d = clamp(q + delta, 0.001, 0.999) - q;\n" +
            "    return texture2D(sTexture, uv + uFxBasis.xy * d.x + uFxBasis.zw * d.y).rgb;\n" +
            "}\n" +
            "vec4 fxSample(vec2 uv, vec2 q) {\n" +
            "    vec4 base = texture2D(sTexture, uv);\n" +
            "    if (uFxMode == 0) return base;\n" +
            "    vec2 delta = q - uFxFace.xy;\n" +
            "    float d = length(delta / max(uFxFace.zw, vec2(0.01)));\n" +
            "    if (d >= 1.27) return base;\n" +
            "    vec3 col = base.rgb;\n" +
            "    float amount = 1.0 - smoothstep(0.86, 1.12, d);\n" +
            "    if (uFxMode == 1) {\n" +
            "        float cell = max(0.012, uFxFace.z * 0.22);\n" +
            "        vec2 centre = (floor(delta / cell) + 0.5) * cell;\n" +
            "        col = fxTap(uv, q, centre - delta);\n" +
            "    } else if (uFxMode == 2) {\n" +
            "        vec2 r = uFxFace.zw * 0.19;\n" +
            "        col = vec3(0.0);\n" +
            "        for (int i = 0; i < 16; i++) {\n" +
            "            float t = float(i) + 0.5;\n" +
            "            vec2 dir = vec2(cos(t * 2.4), sin(t * 2.4));\n" +
            "            col += fxTap(uv, q, r * dir * sqrt(t / 16.0)) * 0.0625;\n" +
            "        }\n" +
            "    } else if (uFxMode == 3) {\n" +
            "        vec2 r = uFxFace.zw * 0.032;\n" +
            "        float weight = 1.0;\n" +
            "        for (int i = 0; i < 8; i++) {\n" +
            "            float t = float(i) * 0.785398;\n" +
            "            vec3 tap = fxTap(uv, q, r * vec2(cos(t), sin(t)));\n" +
            "            vec3 diff = tap - base.rgb;\n" +
            "            float w = exp(-dot(diff, diff) * 21.0);\n" +
            "            col += tap * w; weight += w;\n" +
            "        }\n" +
            "        col = min(col / weight * 1.04 + vec3(0.014, 0.010, 0.008), vec3(1.0));\n" +
            "        amount = 0.85 * (1.0 - smoothstep(0.62, 1.06, d));\n" +
            "    } else if (uFxMode == 4) {\n" +
            "        float bulge = 0.45 * (1.0 - smoothstep(0.0, 1.27, d));\n" +
            "        col = fxTap(uv, q, -delta * bulge);\n" +
            "        amount = 1.0;\n" +
            "    }\n" +
            "    return vec4(mix(base.rgb, col, amount), base.a);\n" +
            "}\n";

    static final class Uniforms {
        private final int mode, face, basis;
        private final float[] axes = new float[4];

        Uniforms(int program) {
            mode = GLES20.glGetUniformLocation(program, "uFxMode");
            face = GLES20.glGetUniformLocation(program, "uFxFace");
            basis = GLES20.glGetUniformLocation(program, "uFxBasis");
        }

        void bind(NexogramFaceMaskRenderer renderer, int texture, float[] matrix, FloatBuffer coords) {
            if (mode < 0) return;
            Source s = renderer == null ? null : renderer.find(texture);
            if (s == null || !s.visible) {
                GLES20.glUniform1i(mode, 0);
                return;
            }
            NexogramRoundFaceFx.textureBasis(matrix, coords.get(0), coords.get(1), coords.get(2),
                    coords.get(3), coords.get(4), coords.get(5), axes);
            GLES20.glUniform4fv(basis, 1, axes, 0);
            GLES20.glUniform4fv(face, 1, s.oval, 0);
            GLES20.glUniform1i(mode, renderer.mode);
        }
    }

    private static final class Source {
        final float[] oval = new float[4];
        final byte[] bytes = new byte[BYTE_COUNT];
        volatile NexogramRoundFaceFx.FaceTracker tracker = new NexogramRoundFaceFx.FaceTracker();
        volatile boolean busy;
        int texture, pbo, transform;
        long lastRead, pendingAt, lastLog;
        boolean visible;

        void reset() {
            tracker = new NexogramRoundFaceFx.FaceTracker(); // late worker results belong to the old camera
            visible = false;
            lastRead = pendingAt = 0;
        }
    }

    private final Source[] sources = {new Source(), new Source()};
    private final int[] ids = new int[1];
    private final int[] viewport = new int[4];
    private final ByteBuffer direct = ByteBuffer.allocateDirect(BYTE_COUNT);
    private final HandlerThread thread = new HandlerThread("NexogramFaceDetect");
    private final Handler worker;
    private int fbo, sampleTexture;
    private boolean usePbo;
    private volatile int mode;
    private volatile boolean released;
    private boolean failed;

    // Worker only. No pixels, identities or face landmarks are written to disk.
    private final int[] pixels = new int[DETECT_SIZE * DETECT_SIZE];
    private final float[] detectedOval = new float[4];
    private Bitmap bitmap;
    private FaceDetector detector;
    private long nextInit;
    private boolean checked;
    private boolean operational;
    private boolean detectionErrorLogged;

    NexogramFaceMaskRenderer() {
        thread.start();
        worker = new Handler(thread.getLooper());
        String version = GLES20.glGetString(GLES20.GL_VERSION);
        usePbo = Build.VERSION.SDK_INT >= 24 && version != null && version.startsWith("OpenGL ES 3.");
        if (BuildVars.DEBUG_VERSION) Log.d(TAG, "GL=" + version + " pbo=" + usePbo + " detect=" + DETECT_SIZE);
    }

    private Source find(int texture) {
        if (mode == 0 || texture == 0) return null;
        for (Source s : sources) if (s.texture == texture) return s;
        return null;
    }

    void resetTracker() {
        for (Source source : sources) source.reset();
    }

    void setMode(int value) {
        if (mode == value) return;
        if (value == 0) resetTracker();
        mode = value;
        if (BuildVars.DEBUG_VERSION) Log.d(TAG, "mode=" + value);
    }

    // Called after updateTexImage, before either destination is drawn. One snapshot for both draws.
    void onFrame(RoundVideoOverlayRenderer overlay, int input, int texture, float[] matrix,
                 FloatBuffer coordinates, int rotation) {
        if (mode == 0 || failed || released) return;
        Source s = sources[input];
        int transform = rotation;
        for (int i = 0; i < 6; i++) {
            if (i == 2 || i == 3) continue;
            transform = transform * 31 + (matrix[i] > .01f ? 1 : matrix[i] < -.01f ? -1 : 0);
        }
        if (s.texture != texture || transform != s.transform) {
            s.reset();
            s.texture = texture;
            s.transform = transform;
        }
        long now = SystemClock.uptimeMillis();
        s.visible = s.tracker.sample(now, s.oval);
        if (s.busy) return;
        if (s.pendingAt != 0) {
            collect(s, input);
            if (s.busy) return;
        }
        if (now - s.lastRead < DETECT_INTERVAL_MS) return;
        s.lastRead = now;
        GLES20.glGetIntegerv(GLES20.GL_FRAMEBUFFER_BINDING, ids, 0);
        int target = ids[0];
        GLES20.glGetIntegerv(GLES20.GL_VIEWPORT, viewport, 0);
        try {
            if (fbo == 0) createTarget();
            if (failed || fbo == 0) return;
            overlay.sampleCamera(texture, matrix, coordinates, fbo, DETECT_SIZE);
            if (usePbo) {
                if (s.pbo == 0) {
                    GLES20.glGenBuffers(1, ids, 0);
                    s.pbo = ids[0];
                    GLES30.glBindBuffer(GLES30.GL_PIXEL_PACK_BUFFER, s.pbo);
                    GLES30.glBufferData(GLES30.GL_PIXEL_PACK_BUFFER, BYTE_COUNT, null, GLES30.GL_STREAM_READ);
                } else {
                    GLES30.glBindBuffer(GLES30.GL_PIXEL_PACK_BUFFER, s.pbo);
                }
                GLES30.glReadPixels(0, 0, DETECT_SIZE, DETECT_SIZE, GLES20.GL_RGBA, GLES20.GL_UNSIGNED_BYTE, 0);
                GLES30.glBindBuffer(GLES30.GL_PIXEL_PACK_BUFFER, 0);
                if (GLES20.glGetError() == GLES20.GL_NO_ERROR) {
                    s.pendingAt = now;
                    return;
                }
                usePbo = false;
                Log.w(TAG, "Falling back to direct RGBA readback");
            }
            direct.clear();
            GLES20.glReadPixels(0, 0, DETECT_SIZE, DETECT_SIZE, GLES20.GL_RGBA, GLES20.GL_UNSIGNED_BYTE, direct);
            if (GLES20.glGetError() != GLES20.GL_NO_ERROR) return; // never resubmit stale pixels
            direct.rewind();
            direct.get(s.bytes);
            submit(s, input, now);
        } catch (RuntimeException e) {
            failed = true;
            resetTracker();
            Log.e(TAG, "Sampling disabled for this session", e);
        } finally {
            if (usePbo) GLES30.glBindBuffer(GLES30.GL_PIXEL_PACK_BUFFER, 0);
            GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, target);
            GLES20.glViewport(viewport[0], viewport[1], viewport[2], viewport[3]);
        }
    }

    private void collect(Source s, int input) {
        long capturedAt = s.pendingAt;
        s.pendingAt = 0;
        if (!usePbo || SystemClock.uptimeMillis() - capturedAt > NexogramRoundFaceFx.HOLD_TIMEOUT_MS) return;
        try {
            GLES30.glBindBuffer(GLES30.GL_PIXEL_PACK_BUFFER, s.pbo);
            ByteBuffer data = (ByteBuffer) GLES30.glMapBufferRange(GLES30.GL_PIXEL_PACK_BUFFER,
                    0, BYTE_COUNT, GLES30.GL_MAP_READ_BIT);
            if (data != null) {
                try {
                    data.rewind();
                    data.get(s.bytes);
                } finally {
                    usePbo = GLES30.glUnmapBuffer(GLES30.GL_PIXEL_PACK_BUFFER);
                }
                if (usePbo) submit(s, input, capturedAt);
            } else {
                usePbo = false;
            }
        } catch (RuntimeException e) {
            usePbo = false;
            Log.w(TAG, "PBO mapping unavailable", e);
        } finally {
            GLES30.glBindBuffer(GLES30.GL_PIXEL_PACK_BUFFER, 0);
        }
    }

    private void createTarget() {
        GLES20.glGenTextures(1, ids, 0);
        sampleTexture = ids[0];
        GLES20.glActiveTexture(GLES20.GL_TEXTURE0);
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, sampleTexture);
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_LINEAR);
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_LINEAR);
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_S, GLES20.GL_CLAMP_TO_EDGE);
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_T, GLES20.GL_CLAMP_TO_EDGE);
        GLES20.glTexImage2D(GLES20.GL_TEXTURE_2D, 0, GLES20.GL_RGBA, DETECT_SIZE, DETECT_SIZE, 0,
                GLES20.GL_RGBA, GLES20.GL_UNSIGNED_BYTE, null);
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, 0);
        GLES20.glGenFramebuffers(1, ids, 0);
        fbo = ids[0];
        GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, fbo);
        GLES20.glFramebufferTexture2D(GLES20.GL_FRAMEBUFFER, GLES20.GL_COLOR_ATTACHMENT0,
                GLES20.GL_TEXTURE_2D, sampleTexture, 0);
        if (fbo == 0 || GLES20.glCheckFramebufferStatus(GLES20.GL_FRAMEBUFFER) != GLES20.GL_FRAMEBUFFER_COMPLETE) {
            failed = true;
            Log.e(TAG, "Detector framebuffer unavailable");
        }
    }

    private void submit(Source s, int input, long capturedAt) {
        NexogramRoundFaceFx.FaceTracker target = s.tracker;
        s.busy = true;
        if (!worker.post(() -> {
            try {
                if (!released && s.tracker == target) detect(s, input, target, capturedAt);
            } catch (RuntimeException | LinkageError e) {
                if (!detectionErrorLogged) Log.w(TAG, "Face detection unavailable", e);
                detectionErrorLogged = true;
                nextInit = SystemClock.uptimeMillis() + 2000;
                releaseDetector();
            } finally {
                s.busy = false;
            }
        })) s.busy = false;
    }

    private void detect(Source s, int input, NexogramRoundFaceFx.FaceTracker target, long capturedAt) {
        long now = SystemClock.uptimeMillis();
        if (now < nextInit) return;
        if (detector == null) {
            detector = new FaceDetector.Builder(ApplicationLoader.applicationContext)
                    .setTrackingEnabled(false) // shared detector, independent smoothing per input
                    .setProminentFaceOnly(true)
                    .setMinFaceSize(.10f)
                    .setMode(FaceDetector.FAST_MODE)
                    .setLandmarkType(FaceDetector.NO_LANDMARKS)
                    .setClassificationType(FaceDetector.NO_CLASSIFICATIONS)
                    .build();
        }
        boolean ready = detector.isOperational();
        if (BuildVars.DEBUG_VERSION && (ready != operational || !checked)) {
            Log.d(TAG, "isOperational=" + ready);
        }
        checked = true;
        operational = ready;
        if (!ready) {
            nextInit = now + 2000;
            return;
        }
        nextInit = 0;
        if (bitmap == null) bitmap = Bitmap.createBitmap(DETECT_SIZE, DETECT_SIZE, Bitmap.Config.ARGB_8888);
        NexogramRoundFaceFx.rgbaToArgb(s.bytes, DETECT_SIZE, DETECT_SIZE, pixels);
        bitmap.setPixels(pixels, 0, DETECT_SIZE, 0, 0, DETECT_SIZE, DETECT_SIZE);
        SparseArray<Face> faces = detector.detect(new Frame.Builder().setBitmap(bitmap).build());
        Face best = null;
        float area = 0;
        for (int i = 0; faces != null && i < faces.size(); i++) {
            Face face = faces.valueAt(i);
            if (face == null) continue;
            PointF p = face.getPosition();
            float w = face.getWidth(), h = face.getHeight();
            if (w * h > area && NexogramRoundFaceFx.validBox(p.x, p.y, w, h, DETECT_SIZE)) {
                best = face;
                area = w * h;
            }
        }
        if (released || s.tracker != target) return;
        if (BuildVars.DEBUG_VERSION && now - s.lastLog >= 500) {
            s.lastLog = now;
            Log.d(TAG, "input=" + input + " mode=" + mode + " bbox=" + (best == null ? "none" :
                    Math.round(best.getPosition().x) + "," + Math.round(best.getPosition().y)
                            + "," + Math.round(best.getWidth()) + "," + Math.round(best.getHeight()))
                    + " ageMs=" + (SystemClock.uptimeMillis() - capturedAt));
        }
        if (best == null) return;
        PointF p = best.getPosition();
        NexogramRoundFaceFx.boxToGlOval(p.x, p.y, best.getWidth(), best.getHeight(),
                DETECT_SIZE, DETECT_SIZE, detectedOval);
        target.updateDetection(detectedOval[0], detectedOval[1], detectedOval[2], detectedOval[3], capturedAt);
    }

    private void releaseDetector() {
        if (detector != null) {
            try {
                detector.release();
            } catch (RuntimeException | LinkageError e) {
                Log.w(TAG, "FaceDetector release failed", e);
            }
            detector = null;
        }
        operational = false;
    }

    void release() {
        released = true;
        worker.post(() -> {
            releaseDetector();
            if (bitmap != null) bitmap.recycle();
            thread.quitSafely();
        });
        for (Source s : sources) {
            if (s.pbo != 0) {
                ids[0] = s.pbo;
                GLES20.glDeleteBuffers(1, ids, 0);
            }
        }
        ids[0] = fbo;
        GLES20.glDeleteFramebuffers(1, ids, 0);
        ids[0] = sampleTexture;
        GLES20.glDeleteTextures(1, ids, 0);
    }
}
