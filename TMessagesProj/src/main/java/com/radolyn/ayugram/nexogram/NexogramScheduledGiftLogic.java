package com.radolyn.ayugram.nexogram;

import java.util.ArrayList;
import java.util.List;

/**
 * Pure validation, entity serialization (including custom/premium emoji),
 * and dry-run safety policy for scheduled Star Gifts.
 * Zero Android dependencies; covered by NexogramVoiceAndGiftTest.
 */
public final class NexogramScheduledGiftLogic {

    public static final class EmojiEntityRecord {
        public final int offset;
        public final int length;
        public final long documentId;

        public EmojiEntityRecord(int offset, int length, long documentId) {
            this.offset = offset;
            this.length = length;
            this.documentId = documentId;
        }
    }

    private NexogramScheduledGiftLogic() {
    }

    /**
     * Validates a scheduled gift request. Returns null when valid, or Russian error message.
     */
    public static String validate(long giftId, long dialogId, long triggerAtMs, long nowMs) {
        if (giftId <= 0L) {
            return "Не выбран подарок";
        }
        if (dialogId == 0L) {
            return "Не выбран получатель";
        }
        if (triggerAtMs <= nowMs + 5_000L) {
            return "Выберите время в будущем";
        }
        return null;
    }

    /**
     * Strictly guarantees dry-run mode NEVER invokes payments.sendStarsForm.
     */
    public static boolean shouldChargeStars(boolean dryRun) {
        return !dryRun;
    }

    public static String serializeEntities(List<EmojiEntityRecord> list) {
        if (list == null || list.isEmpty()) {
            return "";
        }
        StringBuilder sb = new StringBuilder();
        for (EmojiEntityRecord r : list) {
            if (r == null || r.length <= 0 || r.documentId == 0L) continue;
            if (sb.length() > 0) sb.append(';');
            sb.append(r.offset).append(':').append(r.length).append(':').append(r.documentId);
        }
        return sb.toString();
    }

    public static List<EmojiEntityRecord> deserializeEntities(String raw) {
        List<EmojiEntityRecord> out = new ArrayList<>();
        if (raw == null || raw.trim().isEmpty()) {
            return out;
        }
        String[] parts = raw.split(";");
        for (String part : parts) {
            String[] fields = part.trim().split(":");
            if (fields.length != 3) continue;
            try {
                int off = Integer.parseInt(fields[0].trim());
                int len = Integer.parseInt(fields[1].trim());
                long docId = Long.parseLong(fields[2].trim());
                if (off >= 0 && len > 0 && docId != 0L) {
                    out.add(new EmojiEntityRecord(off, len, docId));
                }
            } catch (NumberFormatException ignored) {
            }
        }
        return out;
    }

    public static String formatDryRunSummary(
            long starsAmount,
            boolean anonymous,
            boolean upgrade,
            int customEmojiCount,
            String messageText
    ) {
        StringBuilder sb = new StringBuilder();
        sb.append("Проверка Telegram пройдена (звёзды НЕ списаны)\n\n");
        sb.append("Цена: ").append(starsAmount).append(" зв.\n");
        sb.append("Анонимно: ").append(anonymous ? "да" : "нет").append('\n');
        sb.append("С улучшением: ").append(upgrade ? "да" : "нет").append('\n');
        sb.append("Премиум-эмодзи: ").append(customEmojiCount).append('\n');
        if (messageText != null && !messageText.trim().isEmpty()) {
            sb.append("Текст: ").append(messageText.trim());
        }
        return sb.toString().trim();
    }

    public static boolean isReadyToTrigger(long triggerAtMs, long nowMs) {
        return triggerAtMs <= nowMs;
    }

    public static String formatScheduledCountdown(long triggerAtMs, long nowMs) {
        long diffMs = triggerAtMs - nowMs;
        if (diffMs <= 0L) {
            return "Готово к отправке";
        }
        long sec = diffMs / 1000L;
        if (sec < 60L) {
            return "через " + Math.max(1L, sec) + " сек";
        }
        long min = sec / 60L;
        if (min < 60L) {
            return "через " + min + " мин";
        }
        long hours = min / 60L;
        if (hours < 24L) {
            return "через " + hours + " ч";
        }
        long days = hours / 24L;
        return "через " + days + " дн.";
    }

    public static String validateCaptionLength(String text) {
        if (text != null && text.length() > 255) {
            return "Подпись к подарку не длиннее 255 символов";
        }
        return null;
    }

    public static long computePresetMinutes(long nowMs, int minutes) {
        return nowMs + Math.max(1, minutes) * 60_000L;
    }

    public static String formatScheduleItemSummary(
            boolean anonymous,
            boolean upgrade,
            int emojiCount,
            String text,
            long triggerAtMs,
            long nowMs
    ) {
        StringBuilder sb = new StringBuilder();
        sb.append(formatScheduledCountdown(triggerAtMs, nowMs));
        sb.append(" • ");
        sb.append(anonymous ? "Анонимно" : "От вашего имени");
        if (upgrade) {
            sb.append(" • Улучшение");
        }
        if (emojiCount > 0) {
            sb.append(" • Премиум-эмодзи: ").append(emojiCount);
        }
        if (text != null && !text.trim().isEmpty()) {
            String trimmed = text.trim();
            if (trimmed.length() > 36) trimmed = trimmed.substring(0, 33) + "...";
            sb.append("\n«").append(trimmed).append("»");
        }
        return sb.toString();
    }
}
