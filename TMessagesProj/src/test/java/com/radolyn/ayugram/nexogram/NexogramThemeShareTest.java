package com.radolyn.ayugram.nexogram;

import org.junit.Test;
import java.nio.ByteBuffer;
import java.util.Base64;
import java.util.zip.CRC32;
import static org.junit.Assert.*;
import static com.radolyn.ayugram.nexogram.NexogramDesign.*;
import static com.radolyn.ayugram.nexogram.NexogramThemeShare.*;

public class NexogramThemeShareTest {
    @Test public void fullSnapshot() {
        NexogramDesign d = DEFAULT;
        for (Level l : Level.values()) d = d.withLevel(l, 100 - l.ordinal());
        for (Slot s : Slot.values()) d = d.withColor(s, 0xff000000 | s.ordinal());
        for (Shape shape : Shape.values()) {
            String link = encode(d, shape);
            assertTrue(link.matches(PREFIX + "[A-Za-z0-9_-]{1,131}"));
            assertEquals(d, decode(link).design);
            assertEquals(shape, decode(link).shape);
        }
        d = DEFAULT.theme(Slot.SEND).withLevel(Level.BLUR, 0);
        assertEquals(d, decode(encode(d, Shape.GEM)).design);
    }

    private final String link = encode(DEFAULT, Shape.CIRCLE);

    @Test public void rejectsDamage() {
        for (int i = 0; i < link.length(); i++) assertNull(decode(link.substring(0, i)));
        assertNull(decode(null));
        assertNull(decode(link.replace("v1", "v2")));
        assertNull(decode(link + "="));
        assertNull(decode(link + new String(new char[100000])));
        assertNull(decode(PREFIX + "B" + link.substring(PREFIX.length() + 1)));
        assertNull(decode(PREFIX + "%" + link.substring(PREFIX.length() + 1)));
    }

    @Test public void rejectsUnknownFieldsEvenWithValidChecksum() {
        for (int offset : new int[]{0, 1, 6, 28}) {
            byte[] data = java.util.Arrays.copyOf(Base64.getUrlDecoder().decode(link.substring(PREFIX.length())),
                    offset == 28 ? 33 : 32);
            data[offset] = (byte) 255;
            CRC32 crc = new CRC32();
            crc.update(data, 0, data.length - 4);
            ByteBuffer.wrap(data).putInt(data.length - 4, (int) crc.getValue());
            assertNull(decode(PREFIX + Base64.getUrlEncoder().withoutPadding().encodeToString(data)));
        }
    }

    @Test public void visibleLinksUseExactUtf16Ranges() {
        String second = encode(DEFAULT.withColor(Slot.ACCENT, 0xff115533), Shape.FLOWER);
        String message = "🌿 Тема «" + link + "».\n(" + second + "), ещё текст";
        java.util.List<String> found = new java.util.ArrayList<>();
        visitLinks(message, (start, end) -> found.add(message.substring(start, end)));
        assertEquals(java.util.Arrays.asList(link, second), found);
    }

    @Test public void doNotLinkPartialOrNestedUris() {
        for (String text : new String[]{"https://site.test/?x=" + link, "не" + link, link + "?ref=test",
                link + "/data", link + ".bad", link + "#fragment", link + "=", link + "%00",
                link + "x", link + "а", link.replace("/v1/", "/v2/"), link.substring(0, link.length()-1)}) {
            visitLinks(text, (start, end) -> fail(text));
        }
    }

    @Test public void importAndUndoAreOneEditIncludingShape() {
        NexogramDesign old = DEFAULT.withColor(Slot.BUTTONS, 0xff123456);
        NexogramStudioSession draft = new NexogramStudioSession(old, Shape.GEM);
        draft.changeShape(Shape.ARCH);
        draft.importTheme(decode(link));
        draft.importTheme(decode(link));
        assertEquals(DEFAULT, draft.value());
        assertEquals(Shape.CIRCLE, draft.shape());
        draft.undo();
        assertEquals(old, draft.value());
        assertEquals(Shape.ARCH, draft.shape());
        draft.undo();
        assertFalse(draft.isDirty());
        assertFalse(draft.canUndo());
    }
}
