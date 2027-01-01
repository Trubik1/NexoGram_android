package com.radolyn.ayugram.nexogram;

import org.telegram.tlgen.TLGen_Rect;
import org.telegram.tlgen.TLGen_VideoMessageDisplayMetadata;
import org.telegram.tlgen.TLGen_VideoMessageMappedTrack;
import org.telegram.tlgen.TLGen_VideoMessageShape;
import org.telegram.tlgen.TLGen_VideoMessageTrackEvent;
import org.telegram.tlgen.TLGen_VideoMessageTrackEventData_videoMessageTrackEventDataShape;
import org.telegram.tlgen.TLGen_VideoMessageTrackEventData_videoMessageTrackEventDataTrackMap;
import org.telegram.utils.recorder.round.RoundVideoSession;
import org.telegram.utils.roundvideo.RoundVideoShapes;

/**
 * Pure policy helpers for round video output quality presets (up to pixel-perfect
 * 1008p FHD+ fullscreen and 1344p QHD+ fullscreen) and gallery-to-round metadata.
 */
public final class NexogramRoundVideoQuality {

    public static final int SIZE_360 = 360;
    public static final int SIZE_480 = 480;
    public static final int SIZE_640 = 640;
    public static final int SIZE_720 = 720;
    public static final int SIZE_1008 = 1008;
    public static final int SIZE_1344 = 1344;

    public static final int BITRATE_360 = 750_000;
    public static final int BITRATE_480 = 1_200_000;
    public static final int BITRATE_640 = 1_600_000;
    public static final int BITRATE_720 = 2_000_000;
    public static final int BITRATE_1008 = 2_800_000;
    public static final int BITRATE_1344 = 3_800_000;

    /** Ordered from lowest to highest for the picker dialog. */
    public static final RoundVideoSession.OutputResolution[] PRESETS = {
            RoundVideoSession.OutputResolution.P360,
            RoundVideoSession.OutputResolution.P480,
            RoundVideoSession.OutputResolution.P640,
            RoundVideoSession.OutputResolution.P720,
            RoundVideoSession.OutputResolution.P1008,
            RoundVideoSession.OutputResolution.P1344
    };

    private NexogramRoundVideoQuality() {}

    /** Resolves the encoder square resolution, never returning null. */
    public static RoundVideoSession.OutputResolution effectiveResolution(
            RoundVideoSession.OutputResolution configured
    ) {
        return configured == null ? RoundVideoSession.OutputResolution.P480 : configured;
    }

    /** Recommended H.264 base bitrate (bps) for a square side length. */
    public static int recommendedBitrate(int size) {
        if (size >= SIZE_1344) return BITRATE_1344;
        if (size >= SIZE_1008) return BITRATE_1008;
        if (size >= SIZE_720) return BITRATE_720;
        if (size >= SIZE_640) return BITRATE_640;
        if (size >= SIZE_480) return BITRATE_480;
        return BITRATE_360;
    }

    /** Ensures higher resolutions never record with a low legacy bitrate. */
    public static int effectiveBitrate(int configuredBitrate, int size) {
        int rec = recommendedBitrate(size);
        if (configuredBitrate <= 0) return rec;
        if (size >= SIZE_640) return Math.max(configuredBitrate, rec);
        return configuredBitrate;
    }

    /** Computes the packed height matching {@code RoundVideoFramePacking.frameHeight(side)}. */
    public static int packedHeight(int side) {
        float scale = side / 480f;
        return (side + Math.round(16f * scale) + Math.round(224f * scale) + 15) / 16 * 16;
    }

    /** Computes a valid encoder-aligned square side for gallery video -> round conversion. */
    public static int gallerySide(int effWidth, int effHeight, int targetSize) {
        int safeTarget = Math.max(256, targetSize);
        int minSrc = Math.max(256, Math.min(Math.max(1, effWidth), Math.max(1, effHeight)));
        int side = Math.min(safeTarget, minSrc);
        return Math.max(256, (side / 16) * 16);
    }

    /** Returns the picker index corresponding to a resolution enum value. */
    public static int presetIndex(RoundVideoSession.OutputResolution resolution) {
        RoundVideoSession.OutputResolution target = effectiveResolution(resolution);
        for (int i = 0; i < PRESETS.length; i++) {
            if (PRESETS[i] == target) return i;
        }
        return 1;
    }

    /** Builds a clean single-shape {@code TLGen_VideoMessageDisplayMetadata} for gallery rounds. */
    public static TLGen_VideoMessageDisplayMetadata buildShapeDisplayMetadata(int shapeId, int side) {
        int normalized = NexogramRoundVideoShape.normalize(shapeId).id;
        if (normalized == RoundVideoShapes.CIRCLE || side <= 0) {
            return null;
        }
        TLGen_VideoMessageDisplayMetadata metadata = new TLGen_VideoMessageDisplayMetadata();

        TLGen_VideoMessageTrackEventData_videoMessageTrackEventDataTrackMap map =
                new TLGen_VideoMessageTrackEventData_videoMessageTrackEventDataTrackMap();
        TLGen_VideoMessageMappedTrack primary = new TLGen_VideoMessageMappedTrack();
        primary.rect = new TLGen_Rect();
        primary.rect.x = 0;
        primary.rect.y = 0;
        primary.rect.w = side * 10;
        primary.rect.h = side * 10;
        map.primary = primary;

        TLGen_VideoMessageTrackEvent mapEvent = new TLGen_VideoMessageTrackEvent();
        mapEvent.pts = 0L;
        mapEvent.instant = true;
        mapEvent.data = map;
        metadata.events.add(mapEvent);

        TLGen_VideoMessageTrackEventData_videoMessageTrackEventDataShape shapeData =
                new TLGen_VideoMessageTrackEventData_videoMessageTrackEventDataShape();
        shapeData.shape = toTlShape(normalized);

        TLGen_VideoMessageTrackEvent shapeEvent = new TLGen_VideoMessageTrackEvent();
        shapeEvent.pts = 0L;
        shapeEvent.instant = true;
        shapeEvent.data = shapeData;
        metadata.events.add(shapeEvent);

        return metadata;
    }

    public static TLGen_VideoMessageShape toTlShape(int shapeId) {
        switch (shapeId) {
            case RoundVideoShapes.HEART:
                return TLGen_VideoMessageShape.videoMessageShapeHeart;
            case RoundVideoShapes.HEXAGON:
                return TLGen_VideoMessageShape.videoMessageShapeHexagon;
            case RoundVideoShapes.SQUIRCLE:
                return TLGen_VideoMessageShape.videoMessageShapeSquircle;
            default:
                return TLGen_VideoMessageShape.videoMessageShapeCircle;
        }
    }

    public static String shortLabel(RoundVideoSession.OutputResolution resolution) {
        int size = effectiveResolution(resolution).getSize();
        if (size == SIZE_1344) return "1344p QHD+";
        if (size == SIZE_1008) return "1008p Full";
        if (size == SIZE_720) return "720p HD";
        return size + "p";
    }

    public static String bitrateLabel(int bitrate) {
        if (bitrate % 1_000_000 == 0) {
            return (bitrate / 1_000_000) + " Мбит/с";
        }
        if (bitrate > 1_000_000) {
            return String.format(java.util.Locale.US, "%.1f Мбит/с", bitrate / 1_000_000f);
        }
        return (bitrate / 1_000) + " кбит/с";
    }
}
