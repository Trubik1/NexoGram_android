package com.radolyn.ayugram.nexogram;

import org.telegram.tgnet.tl.TL_stars;

/**
 * Resolves the optional short caption shown underneath a saved profile gift card.
 */
public final class NexogramGiftCaptionLogic {

    private NexogramGiftCaptionLogic() {
    }

    public static String resolveCaption(TL_stars.SavedStarGift saved, boolean enabled) {
        if (!enabled || saved == null || saved.refunded) {
            return null;
        }
        if (saved.message != null && saved.message.text != null) {
            String direct = saved.message.text.trim().replace('\n', ' ');
            if (!direct.isEmpty()) {
                return direct;
            }
        }
        if (saved.gift != null && saved.gift.attributes != null) {
            for (TL_stars.StarGiftAttribute attr : saved.gift.attributes) {
                if (attr instanceof TL_stars.starGiftAttributeOriginalDetails) {
                    TL_stars.starGiftAttributeOriginalDetails original =
                            (TL_stars.starGiftAttributeOriginalDetails) attr;
                    if (original.message != null && original.message.text != null) {
                        String fallback = original.message.text.trim().replace('\n', ' ');
                        if (!fallback.isEmpty()) {
                            return fallback;
                        }
                    }
                }
            }
        }
        return null;
    }
}
