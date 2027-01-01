package com.radolyn.ayugram.nexogram;

import static com.radolyn.ayugram.nexogram.NexogramDesign.*;
import static com.radolyn.ayugram.nexogram.NexogramDesign.Slot.*;
import static com.radolyn.ayugram.nexogram.NexogramDesignUi.*;
import static org.telegram.messenger.LocaleController.getString;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PorterDuff;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.os.SystemClock;
import android.view.View;

import com.radolyn.ayugram.nexogram.NexogramStudioSession.Section;

import org.telegram.messenger.R;
import org.telegram.messenger.SharedConfig;
import org.telegram.ui.ActionBar.Theme;

/** Self-contained example chat, never reads messages or calls the microphone or camera. */
public final class NexogramDesignPreview extends View {
    private static final float HEIGHT = 184f;
    private static final String[] ZOOM_STOPS = {"0.6", "1×", "3×", "5×"};
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path clip = new Path();
    private final Typeface medium = Typeface.create("sans-serif-medium", Typeface.NORMAL);
    private final Drawable mic, camera, send, attach, smile, pause, cross;
    private final String incoming = getString(R.string.NexogramStudioDemoIn);
    private final String outgoing = getString(R.string.NexogramStudioDemoOut);
    private final String message = getString(R.string.NexogramStudioDemoInput);
    private final String chats = getString(R.string.NexogramStudioDemoChats);
    private final String folders = getString(R.string.NexogramStudioDemoFolders);
    private NexogramDesign design = DEFAULT;
    private Section section = Section.PALETTE;
    private Shape shape = Shape.CIRCLE;
    private Path badge;
    private boolean video;
    private int panel, wallpaper, ink, muted, accent, glass, chip, in, out, inText, outText;
    private float bubbleRadius = 15f;
    private LinearGradient gradient;
    private float width;
    private boolean animate;
    private static final Slot[] SLOTS = Slot.values();
    private final int[] colors = new int[SLOTS.length];

    public NexogramDesignPreview(Context context) {
        super(context);
        mic = asset(R.drawable.input_mic);
        camera = asset(R.drawable.input_video);
        send = asset(R.drawable.send_plane_24);
        attach = asset(R.drawable.input_attach);
        smile = asset(R.drawable.input_smile);
        pause = asset(R.drawable.ic_pause);
        cross = asset(R.drawable.msg_close);
        setOnClickListener(v -> {
            video = !video;
            setSelected(video);
            invalidate();
        });
        bind(DEFAULT, Section.PALETTE);
    }

    private Drawable asset(int id) {
        return getResources().getDrawable(id, getContext().getTheme()).mutate();
    }

    boolean isCamera() { return video; }

    public void showCamera(boolean visible) {
        video = visible;
        setSelected(video);
        invalidate();
    }

    public void bind(NexogramDesign value, Section page) {
        bind(value, page, shape);
    }

    public void bind(NexogramDesign value, Section page, Shape expressiveShape) {
        for (Slot slot : SLOTS) colors[slot.ordinal()] = resolved(value, slot);
        section = page;
        design = value;
        Shape next = expressiveShape == null ? Shape.CIRCLE : expressiveShape;
        if (badge == null || shape != next) {
            shape = next;
            badge = NexogramShapePath.fit(shape, new RectF(-14, -14, 14, 14));
        }
        boolean record = page == Section.RECORDING;
        setClickable(record);
        setFocusable(record);
        setContentDescription(getString(record ? R.string.NexogramStudioPreviewTap : R.string.NexogramStudioPreview));
        wallpaper = NexogramDesignUi.wallpaper(value);
        panel = base(Theme.key_chat_messagePanelBackground) | 0xff000000;
        glass = value.glass(alpha(panel, 215));
        int glassSurface = over(glass, wallpaper);
        for (Slot slot : SLOTS) {
            if (hasDisplayTone(slot) && slot != INCOMING_TEXT && slot != OUTGOING_TEXT) {
                int background = slot == CHAT_SCROLL ? wallpaper : glassSurface;
                colors[slot.ordinal()] = value.onSurface(slot, get(slot), background, 3);
            }
        }
        ink = readable(text(), glassSurface, 4.5);
        muted = readable(secondary(), glassSurface, 4.5);
        chip = resolved(value, CHIPS);
        accent = readable(resolved(value, ACCENT), glassSurface, 4.5);
        in = value.bubble(false, theme(INCOMING), false);
        out = value.bubble(true, theme(OUTGOING), false);
        inText = colors[INCOMING_TEXT.ordinal()] = value.bubbleTextOn(false, base(Theme.key_chat_messageTextIn), over(in, wallpaper));
        outText = colors[OUTGOING_TEXT.ordinal()] = value.bubbleTextOn(true, base(Theme.key_chat_messageTextOut), over(out, wallpaper));
        bubbleRadius = value.bubbleRadiusDp(SharedConfig.bubbleRadius);
        gradient = null;
        animate = record && NexogramChoiceChip.motionEnabled();
        invalidate();
    }

    int displayTone(Slot slot) { return get(slot); }

    private int get(Slot slot) { return colors[slot.ordinal()]; }

    private void rect(Canvas canvas, float left, float top, float right, float bottom, float r, int color) {
        p.setColor(color);
        canvas.drawRoundRect(left, top, right, bottom, r, r, p);
    }

    private void glyph(Canvas canvas, Drawable icon, int x, int y, int size, int tint) {
        icon.setColorFilter(tint, PorterDuff.Mode.SRC_IN);
        icon.setBounds(x - size / 2, y - size / 2, x + size / 2, y + size / 2);
        icon.draw(canvas);
    }

    private void label(Canvas canvas, String text, float x, float y, int color, float size, float available) {
        p.setColor(color);
        p.setTextSize(size);
        float measured = p.measureText(text);
        if (measured > available) {
            p.setTextSize(Math.max(Math.min(11, size), size * available / measured));
            if (p.measureText(text) > available) {
                int end = p.breakText(text, true, Math.max(0, available - p.measureText("…")), null);
                if (end > 0 && Character.isHighSurrogate(text.charAt(end - 1))) end--;
                text = text.substring(0, end) + "…";
            }
        }
        canvas.drawText(text, x, y - (p.ascent() + p.descent()) / 2, p);
    }

    private void panel(Canvas canvas, float x, float y, float w, float h, float radius) {
        // A small sample of detail under glass fades with blur. No off-screen capture during drag.
        canvas.save();
        clip.rewind();
        clip.addRoundRect(x, y, x + w, y + h, radius, radius, Path.Direction.CW);
        canvas.clipPath(clip);
        float softness = design.blur(.5f);
        int veil = alpha(wallpaper, (int) (softness * 220));
        canvas.drawColor(veil);
        canvas.drawColor(glass);
        canvas.restore();
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(1);
        rect(canvas, x, y, x + w, y + h, radius, alpha(0xffffffff, 105));
        p.setStyle(Paint.Style.FILL);
    }

    @Override protected void onDraw(Canvas canvas) {
        float scale = Math.min(getHeight() / HEIGHT, getWidth() / 258f);
        if (scale <= 0) return;
        canvas.save();
        canvas.translate(0, (getHeight() - scale * HEIGHT) / 2f);
        canvas.scale(scale, scale);
        float w = getWidth() / scale;
        if (gradient == null || width != w) {
            gradient = new LinearGradient(0, 0, w, HEIGHT, blend(wallpaper, get(ACCENT), .12f),
                    blend(wallpaper, panel, .38f), Shader.TileMode.CLAMP);
            width = w;
        }
        clip.rewind();
        clip.addRoundRect(0, 0, w, HEIGHT, 21, 21, Path.Direction.CW);
        canvas.clipPath(clip);
        p.setShader(gradient);
        canvas.drawRect(0, 0, w, HEIGHT, p);
        p.setShader(null);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(1.1f);
        p.setColor(alpha(get(ACCENT), 28));
        for (int i = 0; i < 5; i++) {
            canvas.drawCircle(w * .86f, 141, 42 + i * 25, p);
        }
        p.setStyle(Paint.Style.FILL);
        panel(canvas, 8, 8, w - 16, 36, 18);
        p.setTypeface(medium);
        int glassBase = over(glass, wallpaper);
        int selected = blend(glassBase, chip, .16f);
        rect(canvas, 13, 12, 107, 40, 14, selected);
        label(canvas, chats, 24, 26, readable(chip, selected, 4.5), 14, 48);
        rect(canvas, 78, 16, 98, 36, 10, chip);
        label(canvas, "3", 84, 26, foreground(chip), 13, 12);
        label(canvas, folders, 119, 26, muted, 14, w - 185);
        p.setColor(get(BUTTONS));
        int side = Math.round(w) - 29;
        canvas.save();
        canvas.translate(side, 26);
        canvas.drawPath(badge, p);
        canvas.restore();
        p.setColor(foreground(get(BUTTONS)));
        rect(canvas, side - 6, 25, side + 6, 27, 1, p.getColor());
        rect(canvas, side - 1, 20, side + 1, 32, 1, p.getColor());
        p.setTypeface(Typeface.DEFAULT);
        rect(canvas, w - 6, 59, w - 3, 92, 1.5f, get(CHAT_SCROLL));
        if (section == Section.RECORDING) {
            drawRecording(canvas, w);
        } else {
            // Fit a full-size chat radius into the scaled-down preview without flattening the last slider steps.
            float r = bubbleRadius * .75f;
            if (section == Section.CHAT) {
                rect(canvas, 13, 50, 187, 84, r, in);
                label(canvas, incoming, 25, 67, inText, 14.5f, 114);
                int inMeta = readable(base(Theme.key_chat_inTimeText), over(in, wallpaper), 4.5);
                label(canvas, "21:30", 145, 71, inMeta, 11f, 32);

                // Outgoing bubble with reply quote bar + timestamp + read double-check
                float outLeft = w - 184;
                float outRight = w - 13;
                rect(canvas, outLeft, 88, outRight, 127, r, out);
                int outBg = over(out, wallpaper);
                int replyTint = readable(outText, outBg, 4.5);
                rect(canvas, outLeft + 10, 94, outLeft + 12.5f, 106, 1.2f, replyTint);
                label(canvas, incoming, outLeft + 17, 100, replyTint, 11f, 120);
                label(canvas, outgoing, outLeft + 11, 115, outText, 14.5f, 93);
                int check = readable(base(Theme.key_chat_outSentCheckRead), outBg, 3.5);
                label(canvas, "21:31", outRight - 62, 116, readable(base(Theme.key_chat_outTimeText), outBg, 4.5), 11f, 32);
                p.setStrokeWidth(1.6f);
                p.setColor(check);
                canvas.drawLine(outRight - 27, 118, outRight - 24, 121, p);
                canvas.drawLine(outRight - 24, 121, outRight - 17, 114, p);
                canvas.drawLine(outRight - 20, 121, outRight - 13, 114, p);
            } else {
                rect(canvas, 13, 52, 174, 85, r, in);
                if (section == Section.PALETTE) {
                    drawPlayer(canvas);
                } else {
                    label(canvas, incoming, 25, 68, inText, 15, 137);
                }
                rect(canvas, w - 154, 91, w - 13, 124, r, out);
                label(canvas, outgoing, w - 142, 107, outText, 15, 89);
                int check = readable(accent, over(out, wallpaper), 3.5);
                p.setStrokeWidth(1.8f);
                p.setColor(check);
                canvas.drawLine(w - 43, 107, w - 39, 111, p);
                canvas.drawLine(w - 39, 111, w - 31, 102, p);
                canvas.drawLine(w - 35, 111, w - 26, 102, p);
            }
            drawInput(canvas, w);
        }
        canvas.restore();
        if (animate && isShown()) postInvalidateOnAnimation();
    }

    // Show slider color in the palette itself, including inside the color picker.
    private void drawPlayer(Canvas canvas) {
        int base = over(in, wallpaper);
        int track = readable(get(SLIDERS), base, 3.0);
        int play = get(BUTTONS);
        p.setColor(play);
        canvas.drawCircle(32, 68.5f, 11, p);
        p.setColor(foreground(play));
        clip.rewind();
        clip.moveTo(29.5f, 63.5f);
        clip.lineTo(37, 68.5f);
        clip.lineTo(29.5f, 73.5f);
        clip.close();
        canvas.drawPath(clip, p);
        rect(canvas, 51, 66, 122, 71, 2.5f, blend(base, track, .22f));
        rect(canvas, 51, 66, 90, 71, 2.5f, track);
        p.setColor(track);
        canvas.drawCircle(90, 68.5f, 5.5f, p);
        label(canvas, "0:12", 130, 68.5f, readable(secondary(), base, 4.5), 13, 36);
    }

    private void drawInput(Canvas canvas, float w) {
        panel(canvas, 9, 133, w - 69, 42, 21);
        if (section == Section.INPUT) {
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(1.6f);
            rect(canvas, 9, 133, w - 60, 175, 21, get(FOCUS));
            p.setStyle(Paint.Style.FILL);
        }
        glyph(canvas, smile, 31, 154, 23, get(INPUT_ICONS));
        label(canvas, message, 56, 154, muted, 15, w - 172);
        rect(canvas, 50, 144, 52, 164, 1, get(CURSOR));
        rect(canvas, w - 107, 145, w - 104, 158, 1.5f, get(INPUT_SCROLL));
        glyph(canvas, attach, Math.round(w) - 81, 154, 23, get(INPUT_ICONS));
        int button = get(SEND);
        p.setColor(button);
        canvas.drawCircle(w - 31, 154, 21, p);
        glyph(canvas, send, Math.round(w) - 30, 154, 22, foreground(button));
    }

    private void drawRecording(Canvas canvas, float w) {
        float t = animate ? SystemClock.uptimeMillis() % 6000L / 6000f : .45f;
        int button = get(video ? VIDEO : VOICE);
        int control = get(RECORD_CONTROLS);
        int wave = get(WAVE);
        int x = Math.round(w) - 52;
        p.setColor(alpha(wave, 46));
        canvas.drawCircle(x, 88, 34f + 2.8f * (float) Math.sin(t * 25.133f), p);
        p.setColor(button);
        canvas.drawCircle(x, 88, 27, p);
        glyph(canvas, video ? camera : mic, x, 88, 28, foreground(button));
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeCap(Paint.Cap.ROUND);
        p.setStrokeWidth(3);
        int outline = design.recordRing(video, button);
        p.setColor(outline == 0 ? (video ? 0xffffffff : wave) : outline);
        if (video) canvas.drawArc(x - 31, 57, x + 31, 119, -90,
                100 + 114 * (1f - (float) Math.cos(6.283f * t)), false, p);
        p.setStyle(Paint.Style.FILL);
        panel(canvas, 13, 61, w - 117, 54, 18);
        if (video) {
            float step = (w - 125) / ZOOM_STOPS.length;
            int text = design.zoomLabel(over(glass, wallpaper), ink);
            p.setTextAlign(Paint.Align.CENTER);
            p.setTypeface(medium);
            for (int i = 0; i < ZOOM_STOPS.length; i++) {
                float center = 17 + (i + .5f) * step;
                if (i == 1) {
                    p.setColor(button);
                    canvas.drawCircle(center, 88, Math.min(20, step * .47f), p);
                }
                label(canvas, ZOOM_STOPS[i], center, 88, i == 1 ? foreground(button) : text, 14, step - 4);
            }
            p.setTypeface(Typeface.DEFAULT);
            p.setTextAlign(Paint.Align.LEFT);
        } else {
            glyph(canvas, pause, 38, 88, 24, control);
            for (int i = 0; i < (w - 178) / 5; i++) {
                float amplitude = 3 + 11 * Math.abs((float) Math.sin(.56f * i + t * 18.85f))
                        * (.6f + .4f * (float) Math.sin(t * 6.283f - .95f * i));
                rect(canvas, 60 + i * 5, 88 - amplitude, 63 + i * 5, 88 + amplitude, 1.5f, wave);
            }
        }
        panel(canvas, 10, 134, w - 20, 40, 20);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(2);
        rect(canvas, 10, 134, w - 10, 174, 20, get(DICTATION));
        p.setColor(control);
        canvas.drawArc(28, 144, 38, 157, 180, 180, false, p);
        rect(canvas, 25, 151, 41, 163, 3, control);
        p.setStyle(Paint.Style.FILL);
        rect(canvas, 56, 149, 65, 158, 4.5f, wave);
        label(canvas, "0:12", 73, 154, ink, 15, 54);
        if (!video) {
            float phase = animate ? t * 2f % 1f : .25f;
            float age = phase < .8f ? phase / .8f : (1f - phase) / .2f;
            int word = blend(design.liveWordStartOn(accent, over(glass, wallpaper)), ink, liveWordProgress(age));
            label(canvas, outgoing, 122, 154, word, 15, w - 178);
        }
        glyph(canvas, cross, Math.round(w) - 34, 154, 23, control);
    }
}
