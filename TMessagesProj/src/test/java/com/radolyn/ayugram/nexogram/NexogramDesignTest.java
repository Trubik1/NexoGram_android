package com.radolyn.ayugram.nexogram;

import org.junit.Test;
import java.util.HashMap;
import java.util.HashSet;

import static com.radolyn.ayugram.nexogram.NexogramDesign.*;
import static com.radolyn.ayugram.nexogram.NexogramDesign.Slot.*;
import static com.radolyn.ayugram.nexogram.NexogramDesign.Level.*;
import static org.junit.Assert.*;

public class NexogramDesignTest {
    private static final int RED = 0xffd12c41, BLUE = 0xff1762bf, BASE = 0xff8299bc;

    @Test public void vanillaDoesNotAlterThemeOrAlpha() {
        for (Slot slot : Slot.values()) assertEquals(0x456789ab, DEFAULT.color(slot, 0x456789ab));
        assertEquals(0x65432816, DEFAULT.glass(0x65432816));
        assertEquals(18.5f, DEFAULT.blur(18.5f), 0);
        assertEquals(0, DEFAULT.wallpaperOverlay());
        assertFalse(DEFAULT.isCustomized());
    }

    @Test public void oneRecordingColorCoversVideoRingControlsAndDictation() {
        NexogramDesign red = DEFAULT.withColor(VOICE, RED);
        for (Slot child : new Slot[]{VIDEO, RING, WAVE, RECORD_CONTROLS, DICTATION}) {
            assertEquals(child.name(), RED, red.color(child, BASE));
        }
        assertEquals(BASE, red.color(INPUT_ICONS, BASE));
        assertEquals(RED, red.withColor(VIDEO, BLUE).color(VOICE, BASE));
        assertEquals(BLUE, red.withColor(VIDEO, BLUE).color(VIDEO, BASE));
        assertEquals(BLUE, red.withColor(VIDEO, BLUE).color(RING, BASE));
        assertEquals(RED, red.withColor(VIDEO, BLUE).color(WAVE, BASE));
        assertEquals(BASE, red.withColor(VIDEO, BLUE).theme(RING).color(RING, BASE));
        assertEquals(BASE, red.theme(DICTATION).color(DICTATION, BASE));
    }

    @Test public void partialLiveWordsUseRecordingColorAndSettleToExistingText() {
        NexogramDesign d = DEFAULT.withColor(ACCENT, RED).withColor(SEND, BLUE);
        assertEquals(RED, d.liveWordStart(BLUE));
        assertEquals(RED, d.withColor(DICTATION, BLUE).liveWordStart(BASE));
        assertEquals(BLUE, d.withColor(VOICE, BLUE).liveWordStart(BASE));
        assertEquals(BASE, d.theme(VOICE).liveWordStart(BASE));
        assertEquals(BLUE, DEFAULT.liveWordStart(BLUE));
        for (int text : new int[]{0xffffffff, 0xff121212}) {
            for (float time : new float[]{-.3f, 0f, .1f, .2f}) {
                assertEquals(RED, blend(d.liveWordStart(BLUE), text, liveWordProgress(time)));
            }
            assertEquals(.5f, liveWordProgress(.6f), .00001f);
            assertEquals(text, blend(RED, text, liveWordProgress(1f)));
            assertEquals(text, blend(RED, text, liveWordProgress(3f)));
        }
    }

    @Test public void zoomLabelsFollowVideoEvenWhenSendAndSlidersHaveTheirOwnColors() {
        NexogramDesign d = DEFAULT.withColor(ACCENT, RED).withColor(SLIDERS, BLUE).withColor(SEND, BLUE);
        assertEquals(RED, d.zoomLabel(0xffffffff, BASE));
        assertEquals(BLUE, d.withColor(VIDEO, BLUE).zoomLabel(0xffffffff, BASE));
        assertEquals(BLUE, d.withColor(VOICE, BLUE).zoomLabel(0xffffffff, BASE));
        assertEquals(BASE, d.theme(VIDEO).zoomLabel(0xffffffff, BASE));
        assertEquals(BASE, DEFAULT.zoomLabel(0xff202020, BASE));
        for (int background : new int[]{0xff000000, 0xffffffff, 0xff1a2532, 0xfffafafa}) {
            assertTrue(contrast(d.withColor(VIDEO, background).zoomLabel(background, BASE), background) >= 4.5);
        }
    }

    @Test public void particlesUseTheWaveOverrideAndKeepTheStockPaletteOnReset() {
        NexogramDesign value = DEFAULT.withColor(VOICE, RED).withColor(WAVE, BLUE);
        assertEquals(RED, value.color(VOICE, BASE));
        assertEquals(BLUE, value.waveTone(0, BASE));
        assertNotEquals(BLUE, value.waveTone(1, BASE));
        assertEquals(RED, value.inherit(WAVE).waveTone(0, BASE));
        assertEquals(BASE, value.theme(WAVE).waveTone(0, BASE));
        assertEquals(0xff777777, value.withColor(WAVE, 0xff777777).waveTone(0, BASE));
    }

    @Test public void dictationPaletteUsesItsOwnTintAndRestoresTheWallpaperPalette() {
        int[] stops = {1, 2, 3, 4, 5, 6, 7};
        int[] original = stops.clone();
        assertFalse(DEFAULT.fillDictationPalette(stops));
        assertArrayEquals(original, stops);
        NexogramDesign recording = DEFAULT.withColor(VOICE, RED);
        assertTrue(recording.fillDictationPalette(stops));
        assertEquals(RED, stops[0]);
        assertEquals(RED, stops[4]);
        assertNotEquals(stops[1], stops[2]);
        assertTrue(recording.withColor(DICTATION, BLUE).fillDictationPalette(stops));
        assertEquals(BLUE, stops[0]);
        assertEquals(RED, recording.color(VOICE, BASE));
        assertFalse(recording.theme(DICTATION).fillDictationPalette(original));
        assertArrayEquals(new int[]{1, 2, 3, 4, 5, 6, 7}, original);
    }

    @Test public void neutralDictationColorsNeverRevertToTheBlueNightShader() {
        int[] palette = new int[7];
        for (int color : new int[]{0xff000000, 0xff777777, 0xffffffff}) {
            assertTrue(DEFAULT.withColor(DICTATION, color).fillDictationPalette(palette));
            assertEquals(color, palette[0]);
            for (int stop : palette) {
                assertEquals(255, stop >>> 24);
                assertEquals((stop >>> 16) & 255, (stop >>> 8) & 255);
                assertEquals((stop >>> 8) & 255, stop & 255);
            }
        }
    }

    @Test public void videoRingNeverBleedsIntoMicrophoneMode() {
        NexogramDesign value = DEFAULT.withColor(VIDEO, RED).withColor(RING, BLUE);
        assertEquals(0, value.recordRing(false, BASE));
        assertEquals(BLUE, value.recordRing(true, BASE));
        assertNotEquals(RED, value.inherit(RING).recordRing(true, RED));
        assertEquals(0, value.theme(RING).recordRing(true, RED));
    }

    @Test public void explicitTelegramResetWinsOverActiveParent() {
        NexogramDesign config = DEFAULT.withColor(ACCENT, BLUE).withColor(VOICE, RED);
        NexogramDesign reset = config.theme(VIDEO);
        assertEquals(BASE, reset.color(VIDEO, BASE));
        assertEquals(RED, reset.color(WAVE, BASE));
        assertEquals(RED, reset.inherit(VIDEO).color(VIDEO, BASE));
        assertEquals(BLUE, config.color(SEND, BASE));
        assertEquals(BASE, config.theme(VOICE).color(VIDEO, BASE));
        assertEquals(BLUE, config.inherit(VOICE).color(VIDEO, BASE));
        assertEquals(BASE, config.color(INCOMING, BASE));
    }

    @Test public void inputsCanShareAnAccentOrOverrideEachPart() {
        NexogramDesign value = DEFAULT.withColor(ACCENT, BLUE).withColor(INPUT_ICONS, RED)
                .withColor(INPUT_SCROLL, 0xff00ff00).theme(CHAT_SCROLL);
        assertEquals(RED, value.color(INPUT_ICONS, BASE));
        assertEquals(BLUE, value.color(CURSOR, BASE));
        assertEquals(BLUE, value.color(FOCUS, BASE));
        assertEquals(BLUE, value.color(SEND, BASE));
        assertEquals(0xff00ff00, value.color(INPUT_SCROLL, BASE));
        assertEquals(BASE, value.color(CHAT_SCROLL, BASE));
        assertEquals(BASE, DEFAULT.color(INPUT_ICONS, BASE));
    }

    @Test public void presetsAreDistinctAndClearOldOverrides() {
        HashSet<Integer> accents = new HashSet<>();
        for (Preset preset : Preset.values()) {
            NexogramDesign value = preset.design();
            assertTrue(accents.add(value.color(ACCENT, 0)));
            assertEquals(value.color(VOICE, 0), value.color(VIDEO, 0));
            assertEquals(preset, value.preset());
            assertNull(value.withColor(INPUT_ICONS, 0xff010203).preset());
            assertTrue(contrast(foreground(preset.accent), preset.accent) >= 4.5);
            assertTrue(value.level(DENSITY) > 0);
        }
        assertTrue(accents.size() >= 3 && accents.size() <= 5);
    }

    @Test public void everySettingRoundTripsAndKeysRemainUnique() {
        HashMap<String, Object> values = new HashMap<>();
        NexogramDesign design = DEFAULT.withColor(VOICE, RED).theme(SEND).withLevel(DENSITY, 42);
        for (Slot slot : Slot.values()) assertNull(values.put(slot.key, design.raw(slot)));
        for (Level level : Level.values()) assertNull(values.put(level.key, design.level(level)));
        assertEquals("voice_record_accent_color", VOICE.key);
        assertEquals(design, read(values));
        values.put(ACCENT.key, "not a color");
        values.put(BLUR.key, 100000);
        assertEquals(0, read(values).raw(ACCENT));
        assertEquals(100, read(values).level(BLUR));
    }

    @Test public void glassAndWallpaperHaveSafeBoundsAndCanResetIndependently() {
        NexogramDesign value = DEFAULT.withColor(GLASS, RED).withColor(WALLPAPER, BLUE)
                .withLevel(DENSITY, 500).withLevel(BLUR, 100).withLevel(WALLPAPER_STRENGTH, 30);
        assertEquals(255, value.glass(0x55ffffff) >>> 24);
        assertEquals(0, value.glass(0));
        assertEquals(0, value.blur(0), 0);
        assertTrue(value.blur(8) > 8);
        assertEquals(8, value.withLevel(BLUR, -1).blur(8), 0);
        assertEquals(0, value.withLevel(BLUR, 0).blur(8), 0);
        assertEquals(77, value.wallpaperOverlay() >>> 24);
        assertEquals(0, value.theme(WALLPAPER).wallpaperOverlay());
        assertEquals(0x55, value.withLevel(DENSITY, -1).glass(0x55ffffff) >>> 24);
    }

    @Test public void dialogGlassIsOptInAndStillBacksTextWhenTheSliderIsAtZero() {
        int base = 0xffeff2f5;
        assertEquals(base, DEFAULT.dialogGlass(base));
        NexogramDesign value = DEFAULT.withColor(GLASS, RED).withLevel(DENSITY, 0);
        assertEquals(0, value.dialogGlass(0));
        assertEquals(0, value.glass(base) >>> 24);
        assertTrue((value.dialogGlass(base) >>> 24) >= 170);
        assertNotEquals(base & 0xffffff, value.dialogGlass(base) & 0xffffff);
        assertEquals(255, value.withLevel(DENSITY, 100).dialogGlass(base) >>> 24);
        assertEquals(base, value.theme(GLASS).withLevel(DENSITY, -1).dialogGlass(base));
    }

    @Test public void cpuSnapshotsAndNativeGlassUseTheSameBlurControl() {
        assertEquals(8, DEFAULT.blurPixels(8));
        assertEquals(0, DEFAULT.withLevel(BLUR, 0).blurPixels(8));
        assertEquals(1, DEFAULT.withLevel(BLUR, 1).blurPixels(8));
        assertEquals(16, DEFAULT.withLevel(BLUR, 100).blurPixels(8));
        assertEquals(0, DEFAULT.withLevel(BLUR, 100).blurPixels(0));
    }

    @Test public void bubbleColorsStayIndependentAndPreserveSelection() {
        NexogramDesign value = DEFAULT.withColor(INCOMING, RED).withColor(OUTGOING, BLUE);
        assertEquals(RED, value.bubble(false, BASE, false));
        assertEquals(BLUE, value.bubble(true, BASE, false));
        assertNotEquals(BLUE, value.bubble(true, BASE, true));
        assertEquals(BASE, value.theme(OUTGOING).bubble(true, BASE, false));
        assertEquals(153, value.withLevel(BUBBLE_OPACITY, 0).bubble(true, BASE, false) >>> 24);
        assertEquals(255, value.withLevel(BUBBLE_OPACITY, 100).bubble(false, BASE, false) >>> 24);
    }

    @Test public void bubbleTextSupportsAutoContrastAndExplicitOverrides() {
        NexogramDesign dark = DEFAULT.withColor(INCOMING, 0xff101820).withColor(OUTGOING, 0xfff5f7fa);
        assertTrue(contrast(dark.bubbleText(false, 0xff111111, 0), 0xff101820) >= 4.5);
        assertTrue(contrast(dark.bubbleText(true, 0xffffffff, 0), 0xfff5f7fa) >= 4.5);
        NexogramDesign explicit = dark.withColor(INCOMING_TEXT, 0xffffe082).withColor(OUTGOING_TEXT, 0xff1a237e);
        assertEquals(0xffffe082, explicit.bubbleText(false, 0xff111111, 0));
        assertEquals(0xff1a237e, explicit.bubbleText(true, 0xffffffff, 0));
        assertEquals(0xff123456, DEFAULT.bubbleText(false, 0xff123456, 0xff000000));
    }

    @Test public void bubblePairsAndRadiusAndShapesAreValid() {
        for (BubblePair pair : BubblePair.values()) {
            NexogramDesign dark = pair.apply(DEFAULT, true);
            NexogramDesign light = pair.apply(DEFAULT, false);
            assertTrue(pair.matches(dark, true));
            assertTrue(pair.matches(light, false));
            assertFalse(pair.matches(dark, false));
            assertNotEquals(dark.raw(INCOMING), dark.raw(OUTGOING));
            assertNotEquals(light.raw(INCOMING), light.raw(OUTGOING));
            assertTrue(contrast(dark.bubbleText(true, 0xffffffff, dark.raw(OUTGOING)), dark.raw(OUTGOING)) >= 4.5);
            assertTrue(contrast(light.bubbleText(false, 0xff111111, light.raw(INCOMING)), light.raw(INCOMING)) >= 4.5);
        }
        assertEquals(17, DEFAULT.bubbleRadiusDp(17));
        assertEquals(4, DEFAULT.withLevel(BUBBLE_RADIUS, 0).bubbleRadiusDp(17));
        assertEquals(22, DEFAULT.withLevel(BUBBLE_RADIUS, 100).bubbleRadiusDp(17));
        assertEquals(13, DEFAULT.withLevel(BUBBLE_RADIUS, 50).bubbleRadiusDp(17));
        for (Shape shape : Shape.values()) {
            assertEquals(shape, Shape.fromKey(shape.key));
            assertFalse(shape.titleRu.isEmpty());
            assertFalse(shape.titleEn.isEmpty());
        }
        assertEquals(Shape.CIRCLE, Shape.fromKey("unknown"));
        assertEquals(Shape.CIRCLE, Shape.fromKey(null));
    }

    @Test public void textAndControlsStayLegibleOnExtremes() {
        for (int color : new int[]{0xff000000, 0xffffe744, 0xff999999, 0xff614ea0, 0xffffffff}) {
            int fg = foreground(color);
            assertTrue(contrast(fg, color) >= 4.5);
            assertTrue(contrast(readable(color, color, 4.5), color) >= 4.5);
            assertEquals(fg, readable(fg, color, 4.5));
        }
    }

    @Test public void hexInputAcceptsBlackAndWhiteButRejectsAlphaAndInvalidPaste() {
        assertEquals(0xffabcdef, parseHex(" #AbCDef "));
        assertEquals(0xff000000, parseHex("000000"));
        assertEquals(0xffffffff, parseHex("#FFFFFF"));
        assertEquals(0, parseHex("zzzzzz"));
        assertEquals(0, parseHex("#00000000"));
        assertEquals(0, parseHex(null));
        assertEquals("#D12C41", hex(RED));
    }

    @Test public void customTextIsLegibleOnStockAndTranslucentBubblesAndKeepsRawHex() {
        for (boolean out : new boolean[]{true, false}) {
            Slot text = out ? OUTGOING_TEXT : INCOMING_TEXT;
            Slot bubble = out ? OUTGOING : INCOMING;
            for (int wallpaper : new int[]{0xff111624, 0xfff9faff}) {
                for (int color : new int[]{0xffffffff, 0xff0a1935, 0xff646fe2, 0xff7c7c7c}) {
                    NexogramDesign d = DEFAULT.withColor(text, color);
                    assertTrue(contrast(d.bubbleText(out, RED, color), color) >= 4.5);
                    assertEquals(color, d.raw(text));
                    for (int opacity : new int[]{0, 40, 100}) {
                        d = d.withColor(bubble, color).withLevel(BUBBLE_OPACITY, opacity);
                        int visible = over(d.bubble(out, BASE, false), wallpaper);
                        int fg = d.bubbleTextOn(out, RED, visible);
                        assertTrue(contrast(fg, visible) >= 4.5);
                        assertEquals(color, d.raw(text));
                    }
                }
            }
        }
        assertEquals(0x88334455, DEFAULT.bubbleTextOn(true, 0x88334455, 0xff354252));
    }

    @Test public void inheritedAndManualControlsFollowGlassWithoutChangingThemeFallbacks() {
        for (int surface : new int[]{0xff121622, 0xfff1f3fc, 0xff838383}) {
            for (Slot slot : new Slot[]{INPUT_ICONS, CURSOR, RECORD_CONTROLS, WAVE, INPUT_SCROLL, CHAT_SCROLL, FOCUS, DICTATION}) {
                int stock = 0x78abcdef;
                NexogramDesign d = DEFAULT.withColor(ACCENT, surface);
                assertEquals(stock, d.theme(slot).onSurface(slot, stock, surface, 3));
                assertTrue(contrast(d.onSurface(slot, stock, surface, 3), surface) >= 3);
                assertEquals(surface, d.color(slot, stock));
                int safe = foreground(surface);
                assertEquals(safe, d.withColor(slot, safe).onSurface(slot, stock, surface, 3));
            }
        }
        NexogramDesign d = Preset.GARNET.design().withLevel(DENSITY, 0);
        assertEquals(BLUE, d.panelSurface(RED, BLUE));
        assertEquals(RED, DEFAULT.withLevel(DENSITY, 100).panelSurface(RED, BLUE));
        assertEquals(BLUE, over(0x00ffffff, BLUE));
        assertEquals(RED, over(RED, BLUE));
        assertEquals(RED, d.withColor(WALLPAPER, RED).withLevel(WALLPAPER_STRENGTH, 100)
                .wallpaperSurface(0, BLUE));
    }

    @Test public void transcriptionStartsInTheChosenHueOnLightAndDarkPanels() {
        NexogramDesign d = DEFAULT.withColor(ACCENT, RED).withColor(SEND, BLUE);
        assertEquals(RED, d.liveWordStartOn(BLUE, 0xffffffff));
        int night = d.liveWordStartOn(BLUE, 0xff261f28);
        assertTrue(contrast(night, 0xff261f28) >= 4.5);
        assertTrue(((night >> 16) & 255) > (night & 255));
        assertEquals(BLUE, d.theme(VOICE).liveWordStartOn(BLUE, 0xff121315));
        assertEquals(RED, d.raw(ACCENT));
    }
}
