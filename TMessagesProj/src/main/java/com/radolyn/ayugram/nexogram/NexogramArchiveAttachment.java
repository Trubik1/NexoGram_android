package com.radolyn.ayugram.nexogram;

/** Size and seek bounds for in-memory archive previews. */
public final class NexogramArchiveAttachment {
    private NexogramArchiveAttachment() {}

    static int sampleSize(int width, int height) {
        if (width <= 0 || height <= 0 || width > 32768 || height > 32768) return 0;
        int sample = 1;
        while (Math.max(width, height) / sample > 1600) sample *= 2;
        return sample;
    }

    static int readAt(byte[] data, long position, byte[] output, int offset, int count) {
        if (position < 0 || offset < 0 || count < 0 || count > output.length - offset) return -1;
        if (count == 0) return 0;
        if (position >= data.length) return -1;
        int size = Math.min(count, data.length - (int) position);
        System.arraycopy(data, (int) position, output, offset, size);
        return size;
    }

    static boolean image(String kind) {
        return "photo".equals(kind) || "sticker".equals(kind) || "image".equals(kind);
    }

    static boolean video(String kind) {
        return "video".equals(kind) || "round".equals(kind) || "video_note".equals(kind) || "gif".equals(kind);
    }

    static boolean supported(String kind) {
        return image(kind) || video(kind) || "voice".equals(kind) || "audio".equals(kind);
    }
}
