package com.radolyn.ayugram.nexogram;

import org.junit.Test;
import static org.junit.Assert.*;
import static com.radolyn.ayugram.nexogram.NexogramArchiveAttachment.*;

public class NexogramArchiveAttachmentTest {
    @Test public void decodesBoundsBeforeAllocating() {
        assertEquals(1,sampleSize(124,320));
        assertEquals(4,sampleSize(4016,3000));
        assertEquals(0,sampleSize(-1,720));
        assertEquals(0,sampleSize(2,Integer.MAX_VALUE));
    }

    @Test public void randomAccessHandlesShortReadsAndLargeSeeks() {
        byte[] source = {1,2,3,4};
        byte[] target = new byte[4];
        assertEquals(2,readAt(source,2,target,1,3));
        assertArrayEquals(new byte[]{0,3,4,0},target);
        assertEquals(0,readAt(source,4,target,0,0));
        assertEquals(-1,readAt(source,4,target,0,1));
        assertEquals(-1,readAt(source,-1,target,0,1));
        assertEquals(-1,readAt(source,Long.MAX_VALUE,target,0,1));
        assertEquals(-1,readAt(source,0,target,2,Integer.MAX_VALUE));
    }

    @Test public void onlyInlineMediaFormatsCanBeOpened() {
        assertTrue(supported("photo"));
        assertTrue(supported("voice"));
        assertTrue(supported("round"));
        assertTrue(supported("sticker"));
        assertTrue(supported("video"));
        assertTrue(supported("gif"));
        assertTrue(video("gif"));
        assertFalse(image("gif"));
        assertFalse(supported("application"));
        assertFalse(supported("../../anything"));
        assertFalse(supported(null));
    }
}
