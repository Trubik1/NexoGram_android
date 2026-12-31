package com.radolyn.ayugram.nexogram;

import java.nio.ByteBuffer;
import java.util.zip.CRC32;
import static com.radolyn.ayugram.nexogram.NexogramDesign.*;
import static com.radolyn.ayugram.nexogram.NexogramDesign.Slot.*;
import static com.radolyn.ayugram.nexogram.NexogramDesign.Level.*;

/** V1 wire order is fixed, independent of enum ordinals. CRC detects scan/paste damage. */
public final class NexogramThemeShare {
    public static final String PREFIX = "nexogram://theme/v1/";
    private static final Slot[] COLORS = {ACCENT, BUTTONS, SLIDERS, CHIPS, VOICE, VIDEO, RING,
            WAVE, RECORD_CONTROLS, DICTATION, INPUT_ICONS, CURSOR, SEND, FOCUS, INPUT_SCROLL,
            CHAT_SCROLL, INCOMING, INCOMING_TEXT, OUTGOING, OUTGOING_TEXT, GLASS, WALLPAPER};
    private static final Level[] LEVELS = {DENSITY, BLUR, WALLPAPER_STRENGTH, BUBBLE_OPACITY, BUBBLE_RADIUS};
    private static final Shape[] SHAPES = {Shape.CIRCLE, Shape.COOKIE_4, Shape.COOKIE_6, Shape.CLOVER_8,
            Shape.FLOWER, Shape.GEM, Shape.SOFTBURST, Shape.ARCH, Shape.PILL};
    private static final String ABC = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789-_";
    private static final int MAX_BYTES = 1 + LEVELS.length + COLORS.length * 4 + 4;

    public final NexogramDesign design;
    public final Shape shape;

    private NexogramThemeShare(NexogramDesign design, Shape shape) {
        this.design = design;
        this.shape = shape;
    }

    private static int checksum(ByteBuffer b) {
        CRC32 crc = new CRC32();
        crc.update(b.array(), 0, b.position());
        return (int) crc.getValue();
    }

    public static String encode(NexogramDesign design, Shape shape) {
        int id = java.util.Arrays.asList(SHAPES).indexOf(shape);
        if (id < 0 || design == null) throw new IllegalArgumentException();
        ByteBuffer b = ByteBuffer.allocate(MAX_BYTES);
        b.put((byte) id);
        for (Level level : LEVELS) b.put((byte) (design.level(level) + 1));
        for (Slot slot : COLORS) {
            int color = design.raw(slot);
            if (color == INHERIT || color == THEME) b.put((byte) color);
            else b.putInt(0x02000000 | (color & 0xffffff));
        }
        b.putInt(checksum(b));
        // Unpadded base64url, including Android 7 (java.util.Base64 requires API 26).
        StringBuilder out = new StringBuilder(PREFIX);
        int bits = 0, count = 0;
        for (int i = 0; i < b.position(); i++) {
            bits = bits << 8 | (b.get(i) & 255);
            count += 8;
            while (count >= 6) out.append(ABC.charAt((bits >>> (count -= 6)) & 63));
        }
        if (count > 0) out.append(ABC.charAt((bits << (6 - count)) & 63));
        return out.toString();
    }

    /** Returns null for noncanonical, unsupported or corrupt input. */
    public static NexogramThemeShare decode(String link) {
        if (link == null || !link.startsWith(PREFIX)) return null;
        int length = link.length() - PREFIX.length();
        if (length % 4 == 1 || length > (MAX_BYTES * 8 + 5) / 6) return null;
        ByteBuffer b = ByteBuffer.allocate(MAX_BYTES);
        int bits = 0, count = 0;
        for (int i = PREFIX.length(); i < link.length(); i++) {
            int digit = ABC.indexOf(link.charAt(i));
            if (digit < 0) return null;
            bits = bits << 6 | digit;
            count += 6;
            if (count >= 8) b.put((byte) (bits >>> (count -= 8)));
        }
        if ((bits & ((1 << count) - 1)) != 0) return null;
        b.flip();
        if (b.remaining() < 1 + LEVELS.length + COLORS.length + 4) return null;
        int id = b.get() & 255;
        if (id >= SHAPES.length) return null;
        NexogramDesign d = DEFAULT;
        for (Level level : LEVELS) {
            int v = b.get() & 255;
            if (v > 101) return null;
            d = d.withLevel(level, v - 1);
        }
        for (Slot slot : COLORS) {
            if (b.remaining() <= 4) return null;
            int tag = b.get() & 255;
            if (tag <= 1) d = d.withColor(slot, tag);
            else if (tag == 2 && b.remaining() >= 7) {
                d = d.withColor(slot, 0xff000000 | ((b.get() & 255) << 16) | (b.getShort() & 65535));
            } else return null;
        }
        if (b.remaining() != 4 || checksum(b) != b.getInt()) return null;
        return new NexogramThemeShare(d, SHAPES[id]);
    }
}
