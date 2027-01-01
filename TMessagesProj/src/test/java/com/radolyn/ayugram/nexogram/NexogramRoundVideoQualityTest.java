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
    public void packedHeightsAreMultipleOf16AndDualPackingRespects1280Limit() {
        assertEquals(544, NexogramRoundVideoQuality.packedHeight(360));
        assertEquals(720, NexogramRoundVideoQuality.packedHeight(480));
        assertEquals(960, NexogramRoundVideoQuality.packedHeight(640));
        assertEquals(1088, NexogramRoundVideoQuality.packedHeight(720));
        assertEquals(1280, NexogramRoundVideoQuality.packedHeight(848));
        assertTrue(NexogramRoundVideoQuality.allowsDualPacking(360));
        assertTrue(NexogramRoundVideoQuality.allowsDualPacking(480));
        assertTrue(NexogramRoundVideoQuality.allowsDualPacking(640));
        assertTrue(NexogramRoundVideoQuality.allowsDualPacking(720));
        assertTrue(NexogramRoundVideoQuality.allowsDualPacking(848));
        assertFalse(NexogramRoundVideoQuality.allowsDualPacking(1008));
        assertFalse(NexogramRoundVideoQuality.allowsDualPacking(1280));
        for (RoundVideoSession.OutputResolution res : NexogramRoundVideoQuality.PRESETS) {
            assertEquals(0, res.getSize() % 8);
            assertTrue(res.getSize() <= NexogramRoundVideoQuality.TELEGRAM_MAX_SIDE);
        }
    }

    @Test
    public void effectiveResolutionDefaultsTo480WhenNull() {
        assertEquals(RoundVideoSession.OutputResolution.P480,
                NexogramRoundVideoQuality.effectiveResolution(null));
        assertEquals(RoundVideoSession.OutputResolution.P848,
                NexogramRoundVideoQuality.effectiveResolution(RoundVideoSession.OutputResolution.P848));
        assertEquals(RoundVideoSession.OutputResolution.P1008,
                NexogramRoundVideoQuality.effectiveResolution(RoundVideoSession.OutputResolution.P1008));
        assertEquals(RoundVideoSession.OutputResolution.P1280,
                NexogramRoundVideoQuality.effectiveResolution(RoundVideoSession.OutputResolution.P1280));
    }

    @Test
    public void bitrateScalesAndGuardsHighModes() {
        assertEquals(750_000, NexogramRoundVideoQuality.effectiveBitrate(750_000, 360));
        assertEquals(1_200_000, NexogramRoundVideoQuality.effectiveBitrate(0, 480));
        assertEquals(1_600_000, NexogramRoundVideoQuality.effectiveBitrate(1_200_000, 640));
        assertEquals(2_000_000, NexogramRoundVideoQuality.effectiveBitrate(1_200_000, 720));
        assertEquals(2_500_000, NexogramRoundVideoQuality.effectiveBitrate(1_200_000, 848));
        assertEquals(2_800_000, NexogramRoundVideoQuality.effectiveBitrate(1_200_000, 1008));
        assertEquals(3_500_000, NexogramRoundVideoQuality.effectiveBitrate(2_000_000, 1280));
        assertEquals(4_500_000, NexogramRoundVideoQuality.effectiveBitrate(4_500_000, 1280));
    }

    @Test
    public void gallerySideAlignsTo16AndClampsToTelegramMax() {
        assertEquals(1008, NexogramRoundVideoQuality.gallerySide(1080, 1920, 1008));
        assertEquals(1072, NexogramRoundVideoQuality.gallerySide(1080, 1920, 1280));
        assertEquals(1280, NexogramRoundVideoQuality.gallerySide(1440, 2560, 1440));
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
        assertEquals(7, NexogramRoundVideoQuality.PRESETS.length);
        assertEquals(0, NexogramRoundVideoQuality.presetIndex(RoundVideoSession.OutputResolution.P360));
        assertEquals(4, NexogramRoundVideoQuality.presetIndex(RoundVideoSession.OutputResolution.P848));
        assertEquals(5, NexogramRoundVideoQuality.presetIndex(RoundVideoSession.OutputResolution.P1008));
        assertEquals(6, NexogramRoundVideoQuality.presetIndex(RoundVideoSession.OutputResolution.P1280));
        assertEquals("1280p MAX", NexogramRoundVideoQuality.shortLabel(RoundVideoSession.OutputResolution.P1280));
        assertEquals("1008p FHD+", NexogramRoundVideoQuality.shortLabel(RoundVideoSession.OutputResolution.P1008));
        assertEquals("848p Dual", NexogramRoundVideoQuality.shortLabel(RoundVideoSession.OutputResolution.P848));
        assertEquals("2.5 Мбит/с", NexogramRoundVideoQuality.bitrateLabel(2_500_000));
        assertEquals("3.5 Мбит/с", NexogramRoundVideoQuality.bitrateLabel(3_500_000));
    }
}
