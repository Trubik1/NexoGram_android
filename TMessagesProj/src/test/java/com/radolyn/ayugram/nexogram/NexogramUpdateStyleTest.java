package com.radolyn.ayugram.nexogram;

import org.junit.Test;
import static org.junit.Assert.*;
import static com.radolyn.ayugram.nexogram.NexogramDesign.*;

public class NexogramUpdateStyleTest {
    @Test public void shortCardsFitTheirContentsAndLongNotesStayInTheWindow() {
        assertEquals(252, NexogramUpdateStyle.height(252, 520));
        assertEquals(290, NexogramUpdateStyle.height(900, 290));
        assertEquals(0, NexogramUpdateStyle.height(270, 0));
        assertEquals(0, NexogramUpdateStyle.height(-1, 200));
    }

    @Test public void longButtonLabelsStackOnlyWhenTwoEqualTargetsCannotFit() {
        assertTrue(NexogramUpdateStyle.stack(244, 107, 12, 10));
        assertFalse(NexogramUpdateStyle.stack(272, 107, 12, 10));
        assertFalse(NexogramUpdateStyle.stack(400, 108, 12, 10));
        assertTrue(NexogramUpdateStyle.stack(400, 180, 15, 20));
    }

    @Test public void evenAWhiteButtonHasReadableTextAndDarkGlassHasALegibleBacking() {
        for (int color : new int[]{0xff111111, 0xffffffff, 0xff216bd2, 0xffdf1a3b, 0xffeeee00}) {
            NexogramDesign value = DEFAULT.withColor(Slot.BUTTONS, color).withColor(Slot.GLASS, color)
                    .withLevel(Level.DENSITY, 0);
            NexogramUpdateStyle style = new NexogramUpdateStyle(value, true);
            assertEquals(color, style.button);
            assertTrue(contrast(style.onButton, style.button) >= 4.5);
            assertTrue(contrast(style.secondary, style.background) >= 4.5);
            assertTrue(contrast(style.progress, style.background) >= 3);
            int dark = style.frosted(0x9e19202b);
            int light = new NexogramUpdateStyle(value, false).frosted(0xb8ffffff);
            assertTrue((dark >>> 24) > 0 && (dark >>> 24) < 255);
            assertTrue((light >>> 24) > 0 && (light >>> 24) < 255);
            assertTrue(contrast(style.secondary, blend(0xffffffff, dark, (dark >>> 24) / 255f)) >= 4.5);
        }
    }

    @Test public void blurCanBeTurnedOffAndSizeIsHiddenUntilKnown() {
        assertEquals(0, NexogramUpdateStyle.sampleScale(DEFAULT.withLevel(Level.BLUR, 0), false));
        assertEquals(4, NexogramUpdateStyle.sampleScale(DEFAULT, true));
        assertTrue(NexogramUpdateStyle.sampleScale(DEFAULT.withLevel(Level.BLUR, 100), false)
                > NexogramUpdateStyle.sampleScale(DEFAULT.withLevel(Level.BLUR, 20), false));
        assertFalse(NexogramUpdateStyle.showSize(-1));
        assertFalse(NexogramUpdateStyle.showSize(0));
        assertTrue(NexogramUpdateStyle.showSize(123456));
    }
}
