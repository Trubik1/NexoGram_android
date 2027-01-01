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
    public void packedHeightsAreMultipleOf16() {
        assertEquals(544, NexogramRoundVideoQuality.packedHeight(360));
        assertEquals(720, NexogramRoundVideoQuality.packedHeight(480));
        assertEquals(960, NexogramRoundVideoQuality.packedHeight(640));
        assertEquals(1088, NexogramRoundVideoQuality.packedHeight(720));
        assertEquals(1520, NexogramRoundVideoQuality.packedHeight(1008));
        assertEquals(2016, NexogramRoundVideoQuality.packedHeight(1344));
        for (RoundVideoSession.OutputResolution res : NexogramRoundVideoQuality.PRESETS) {
            assertEquals(0, res.getSize() % 8);
            assertEquals(0, NexogramRoundVideoQuality.packedHeight(res.getSize()) % 16);
        }
    }

    @Test
    public void effectiveResolutionDefaultsTo480WhenNull() {
        assertEquals(RoundVideoSession.OutputResolution.P480,
                NexogramRoundVideoQuality.effectiveResolution(null));
        assertEquals(RoundVideoSession.OutputResolution.P1008,
                NexogramRoundVideoQuality.effectiveResolution(RoundVideoSession.OutputResolution.P1008));
        assertEquals(RoundVideoSession.OutputResolution.P1344,
                NexogramRoundVideoQuality.effectiveResolution(RoundVideoSession.OutputResolution.P1344));
    }

    @Test
    public void bitrateScalesAndGuardsHighModes() {
        assertEquals(750_000, NexogramRoundVideoQuality.effectiveBitrate(750_000, 360));
        assertEquals(1_200_000, NexogramRoundVideoQuality.effectiveBitrate(0, 480));
        assertEquals(1_600_000, NexogramRoundVideoQuality.effectiveBitrate(1_200_000, 640));
        assertEquals(2_000_000, NexogramRoundVideoQuality.effectiveBitrate(1_200_000, 720));
        assertEquals(2_800_000, NexogramRoundVideoQuality.effectiveBitrate(1_200_000, 1008));
        assertEquals(3_800_000, NexogramRoundVideoQuality.effectiveBitrate(2_000_000, 1344));
        assertEquals(4_500_000, NexogramRoundVideoQuality.effectiveBitrate(4_500_000, 1344));
    }

    @Test
    public void gallerySideAlignsTo16AndClamps() {
        assertEquals(1008, NexogramRoundVideoQuality.gallerySide(1080, 1920, 1008));
        assertEquals(1072, NexogramRoundVideoQuality.gallerySide(1080, 1920, 1344));
        assertEquals(1344, NexogramRoundVideoQuality.gallerySide(1440, 2560, 1344));
        assertEquals(496, NexogramRoundVideoQuality.gallerySide(500, 900, 640));
        assertEquals(256, NexogramRoundVideoQuality.gallerySide(100, 100, 480));
    }

    @Test
    public void buildShapeDisplayMetadataEmitsValidMapAndShape() {
        assertNull(NexogramRoundVideoQuality.buildShapeDisplayMetadata(RoundVideoShapes.CIRCLE, 480));
        assertNull(NexogramRoundVideoQuality.buildShapeDisplayMetadata(RoundVideoShapes.HEART, 0));

        TLGen_VideoMessageDisplayMetadata meta =
                NexogramRoundVideoQuality.buildShapeDisplayMetadata(RoundVideoShapes.HEART, 1008);
        assertNotNull(meta);
        assertEquals(2, meta.events.size());
        assertTrue(meta.events.get(0).instant);
        assertEquals(0L, meta.events.get(0).pts);
        TLGen_VideoMessageTrackEventData_videoMessageTrackEventDataTrackMap map =
                (TLGen_VideoMessageTrackEventData_videoMessageTrackEventDataTrackMap) meta.events.get(0).data;
        assertEquals(10080, map.primary.rect.w);
        assertEquals(10080, map.primary.rect.h);

        TLGen_VideoMessageTrackEventData_videoMessageTrackEventDataShape shape =
                (TLGen_VideoMessageTrackEventData_videoMessageTrackEventDataShape) meta.events.get(1).data;
        assertEquals(TLGen_VideoMessageShape.videoMessageShapeHeart, shape.shape);
    }

    @Test
    public void presetIndexesAndLabelsAreConsistent() {
        assertEquals(6, NexogramRoundVideoQuality.PRESETS.length);
        assertEquals(0, NexogramRoundVideoQuality.presetIndex(RoundVideoSession.OutputResolution.P360));
        assertEquals(1, NexogramRoundVideoQuality.presetIndex(RoundVideoSession.OutputResolution.P480));
        assertEquals(2, NexogramRoundVideoQuality.presetIndex(RoundVideoSession.OutputResolution.P640));
        assertEquals(3, NexogramRoundVideoQuality.presetIndex(RoundVideoSession.OutputResolution.P720));
        assertEquals(4, NexogramRoundVideoQuality.presetIndex(RoundVideoSession.OutputResolution.P1008));
        assertEquals(5, NexogramRoundVideoQuality.presetIndex(RoundVideoSession.OutputResolution.P1344));
        assertEquals("1344p QHD+", NexogramRoundVideoQuality.shortLabel(RoundVideoSession.OutputResolution.P1344));
        assertEquals("1008p Full", NexogramRoundVideoQuality.shortLabel(RoundVideoSession.OutputResolution.P1008));
        assertEquals("720p HD", NexogramRoundVideoQuality.shortLabel(RoundVideoSession.OutputResolution.P720));
        assertEquals("2.8 Мбит/с", NexogramRoundVideoQuality.bitrateLabel(2_800_000));
        assertEquals("3.8 Мбит/с", NexogramRoundVideoQuality.bitrateLabel(3_800_000));
    }
}
