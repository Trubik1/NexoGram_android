package com.radolyn.ayugram.nexogram;

import org.junit.Test;
import org.telegram.tlgen.TLGen_VideoMessageDisplayMetadata;
import org.telegram.tlgen.TLGen_VideoMessageShape;
import org.telegram.tlgen.TLGen_VideoMessageTrackEventData_videoMessageTrackEventDataShape;
import org.telegram.tlgen.TLGen_VideoMessageTrackEventData_videoMessageTrackEventDataTrackMap;
import org.telegram.utils.recorder.round.RoundVideoSession;
import org.telegram.utils.roundvideo.RoundVideoShapes;

import static org.junit.Assert.*;

public class NexogramRoundVideoQualityTest {

    @Test
    public void iphoneModeOverridesResolutionTo640x960() {
        assertEquals(RoundVideoSession.OutputResolution.P640,
                NexogramRoundVideoQuality.effectiveResolution(RoundVideoSession.OutputResolution.P360, true));
        assertEquals(RoundVideoSession.OutputResolution.P640,
                NexogramRoundVideoQuality.effectiveResolution(RoundVideoSession.OutputResolution.P720, true));
        assertEquals(960, NexogramRoundVideoQuality.packedHeight(640));
        assertEquals(720, NexogramRoundVideoQuality.packedHeight(480));
        assertEquals(1088, NexogramRoundVideoQuality.packedHeight(720));
        assertEquals(544, NexogramRoundVideoQuality.packedHeight(360));
    }

    @Test
    public void effectiveResolutionDefaultsTo480WhenNull() {
        assertEquals(RoundVideoSession.OutputResolution.P480,
                NexogramRoundVideoQuality.effectiveResolution(null, false));
        assertEquals(RoundVideoSession.OutputResolution.P720,
                NexogramRoundVideoQuality.effectiveResolution(RoundVideoSession.OutputResolution.P720, false));
    }

    @Test
    public void bitrateScalesAndGuardsHighModes() {
        assertEquals(750_000, NexogramRoundVideoQuality.effectiveBitrate(750_000, 360, false));
        assertEquals(1_200_000, NexogramRoundVideoQuality.effectiveBitrate(0, 480, false));
        assertEquals(1_600_000, NexogramRoundVideoQuality.effectiveBitrate(750_000, 640, true));
        assertEquals(1_600_000, NexogramRoundVideoQuality.effectiveBitrate(1_200_000, 640, false));
        assertEquals(2_000_000, NexogramRoundVideoQuality.effectiveBitrate(1_200_000, 720, false));
        assertEquals(2_500_000, NexogramRoundVideoQuality.effectiveBitrate(2_500_000, 720, false));
    }

    @Test
    public void gallerySideAlignsTo16AndClamps() {
        assertEquals(480, NexogramRoundVideoQuality.gallerySide(1080, 1920, 480));
        assertEquals(640, NexogramRoundVideoQuality.gallerySide(1080, 1920, 640));
        assertEquals(720, NexogramRoundVideoQuality.gallerySide(1080, 1920, 720));
        assertEquals(496, NexogramRoundVideoQuality.gallerySide(500, 900, 640));
        assertEquals(256, NexogramRoundVideoQuality.gallerySide(100, 100, 480));
    }

    @Test
    public void buildShapeDisplayMetadataEmitsValidMapAndShape() {
        assertNull(NexogramRoundVideoQuality.buildShapeDisplayMetadata(RoundVideoShapes.CIRCLE, 480));
        assertNull(NexogramRoundVideoQuality.buildShapeDisplayMetadata(RoundVideoShapes.HEART, 0));

        TLGen_VideoMessageDisplayMetadata meta =
                NexogramRoundVideoQuality.buildShapeDisplayMetadata(RoundVideoShapes.HEART, 640);
        assertNotNull(meta);
        assertEquals(2, meta.events.size());
        assertTrue(meta.events.get(0).instant);
        assertEquals(0L, meta.events.get(0).pts);
        TLGen_VideoMessageTrackEventData_videoMessageTrackEventDataTrackMap map =
                (TLGen_VideoMessageTrackEventData_videoMessageTrackEventDataTrackMap) meta.events.get(0).data;
        assertEquals(0, map.primary.rect.x);
        assertEquals(0, map.primary.rect.y);
        assertEquals(6400, map.primary.rect.w);
        assertEquals(6400, map.primary.rect.h);

        TLGen_VideoMessageTrackEventData_videoMessageTrackEventDataShape shape =
                (TLGen_VideoMessageTrackEventData_videoMessageTrackEventDataShape) meta.events.get(1).data;
        assertEquals(TLGen_VideoMessageShape.videoMessageShapeHeart, shape.shape);
    }

    @Test
    public void presetIndexesAndLabelsAreConsistent() {
        assertEquals(0, NexogramRoundVideoQuality.presetIndex(RoundVideoSession.OutputResolution.P360));
        assertEquals(1, NexogramRoundVideoQuality.presetIndex(RoundVideoSession.OutputResolution.P480));
        assertEquals(2, NexogramRoundVideoQuality.presetIndex(RoundVideoSession.OutputResolution.P640));
        assertEquals(3, NexogramRoundVideoQuality.presetIndex(RoundVideoSession.OutputResolution.P720));
        assertEquals("720p HD", NexogramRoundVideoQuality.shortLabel(RoundVideoSession.OutputResolution.P720));
        assertEquals("640p", NexogramRoundVideoQuality.shortLabel(RoundVideoSession.OutputResolution.P640));
        assertEquals("750 кбит/с", NexogramRoundVideoQuality.bitrateLabel(750_000));
        assertEquals("1.2 Мбит/с", NexogramRoundVideoQuality.bitrateLabel(1_200_000));
        assertEquals("2 Мбит/с", NexogramRoundVideoQuality.bitrateLabel(2_000_000));
    }
}
