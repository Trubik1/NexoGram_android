package com.radolyn.ayugram.nexogram;

import org.telegram.tgnet.TLRPC;
import org.telegram.tlgen.TLGen_SavedStarGift;
import org.telegram.tlgen.TLGen_StarGiftAttribute;
import org.telegram.tlgen.TLGen_StarGiftAttribute_starGiftAttributeOriginalDetails;

/** Keep Telegram's custom emoji document IDs and UTF-16 ranges when displaying gift captions. */
public final class NexogramGiftCaptionLogic {
    private NexogramGiftCaptionLogic() {}

    private static boolean hasText(TLRPC.TL_textWithEntities message) {
        return message != null && message.text != null && !message.text.trim().isEmpty();
    }

    private static boolean valid(TLRPC.TL_messageEntityCustomEmoji emoji, String text) {
        return (emoji.document_id != 0 || emoji.document != null)
                && emoji.offset >= 0 && emoji.length > 0 && emoji.offset <= text.length() - emoji.length
                && !Character.isLowSurrogate(text.charAt(emoji.offset))
                && !Character.isHighSurrogate(text.charAt(emoji.offset + emoji.length - 1));
    }

    /** The compact and original copies can have different entity lists. Never mix distinct texts. */
    public static TLRPC.TL_textWithEntities withMatchingEmoji(TLRPC.TL_textWithEntities primary,
                                                             TLRPC.TL_textWithEntities other) {
        if (!hasText(primary) || primary.entities == null || other == null || primary == other || !primary.text.equals(other.text)
                || other.entities == null) return primary;
        TLRPC.TL_textWithEntities result = primary;
        for (TLRPC.MessageEntity entity : other.entities) {
            if (!(entity instanceof TLRPC.TL_messageEntityCustomEmoji emoji) || !valid(emoji, primary.text)) continue;
            boolean exists = false;
            for (TLRPC.MessageEntity present : result.entities) {
                if (present instanceof TLRPC.TL_messageEntityCustomEmoji
                        && present.offset < emoji.offset + emoji.length && present.offset + present.length > emoji.offset) {
                    exists = true;
                    break;
                }
            }
            if (exists) continue;
            if (result == primary) {
                result = new TLRPC.TL_textWithEntities();
                result.text = primary.text;
                result.entities.addAll(primary.entities);
            }
            result.entities.add(emoji);
        }
        return result;
    }

    public static TLRPC.TL_textWithEntities message(TLGen_SavedStarGift saved) {
        if (saved == null || saved.refunded) return null;
        if (saved.gift != null && saved.gift.attributes != null) {
            for (TLGen_StarGiftAttribute attr : saved.gift.attributes) {
                if (attr instanceof TLGen_StarGiftAttribute_starGiftAttributeOriginalDetails original && hasText(original.message)) {
                    return hasText(saved.message) ? withMatchingEmoji(saved.message, original.message) : original.message;
                }
            }
        }
        return hasText(saved.message) ? saved.message : null;
    }

    /** A non-interactive, single-line preview. The full card retains the original text and formatting. */
    public static TLRPC.TL_textWithEntities preview(TLGen_SavedStarGift saved, boolean enabled) {
        TLRPC.TL_textWithEntities source = enabled ? message(saved) : null;
        if (source == null) return null;
        TLRPC.TL_textWithEntities result = new TLRPC.TL_textWithEntities();
        String trimmed = source.text.trim();
        int start = source.text.indexOf(trimmed);
        // Keep one UTF-16 code unit for each removed line break, including both halves of CRLF.
        result.text = trimmed.replace('\n', ' ').replace('\r', ' ');
        if (source.entities == null) return result;
        for (TLRPC.MessageEntity entity : source.entities) {
            if (!(entity instanceof TLRPC.TL_messageEntityCustomEmoji emoji) || !valid(emoji, source.text)
                    || emoji.offset < start || emoji.offset + emoji.length > start + trimmed.length()) continue;
            TLRPC.TL_messageEntityCustomEmoji copy = new TLRPC.TL_messageEntityCustomEmoji();
            copy.offset = emoji.offset - start;
            copy.length = emoji.length;
            copy.document_id = emoji.document_id;
            copy.document = emoji.document;
            result.entities.add(copy);
        }
        return result;
    }

    public static String resolveCaption(TLGen_SavedStarGift saved, boolean enabled) {
        TLRPC.TL_textWithEntities caption = preview(saved, enabled);
        return caption == null ? null : caption.text;
    }
}
