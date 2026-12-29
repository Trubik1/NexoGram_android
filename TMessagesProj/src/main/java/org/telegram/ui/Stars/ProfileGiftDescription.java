package org.telegram.ui.Stars;

import org.telegram.tgnet.tl.TL_stars;

final class ProfileGiftDescription {
    private ProfileGiftDescription() {}

    static boolean needsDetails(TL_stars.SavedStarGift saved) {
        return saved != null && !saved.refunded && saved.gift instanceof TL_stars.TL_starGiftUnique
                && saved.gift.slug != null && !saved.gift.slug.isEmpty()
                && (saved.message == null || saved.message.text == null || saved.message.text.isEmpty())
                && details(saved.gift) == null;
    }

    private static TL_stars.starGiftAttributeOriginalDetails details(TL_stars.StarGift gift) {
        for (TL_stars.StarGiftAttribute attribute : gift.attributes) {
            if (attribute instanceof TL_stars.starGiftAttributeOriginalDetails original) return original;
        }
        return null;
    }

    static boolean merge(TL_stars.SavedStarGift saved, TL_stars.StarGift full) {
        if (!needsDetails(saved) || !(full instanceof TL_stars.TL_starGiftUnique)
                || saved.gift.id != full.id || !saved.gift.slug.equals(full.slug)) return false;
        TL_stars.starGiftAttributeOriginalDetails original = details(full);
        if (original == null) return false;
        saved.gift.attributes.add(original);
        return true;
    }
}
