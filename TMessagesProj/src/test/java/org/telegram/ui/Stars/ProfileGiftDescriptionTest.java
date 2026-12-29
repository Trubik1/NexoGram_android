package org.telegram.ui.Stars;

import org.junit.Test;
import org.telegram.tgnet.TLRPC;
import org.telegram.tgnet.tl.TL_stars;
import static org.junit.Assert.*;

public class ProfileGiftDescriptionTest {
    private static TL_stars.TL_starGiftUnique gift(long id) {
        TL_stars.TL_starGiftUnique gift = new TL_stars.TL_starGiftUnique();
        gift.id = id;
        gift.slug = "Star-" + id;
        return gift;
    }

    @Test public void restoresOnlyOriginalDetailsOnce() {
        TL_stars.SavedStarGift saved = new TL_stars.TL_savedStarGift();
        saved.gift = gift(1);
        TL_stars.StarGift full = gift(1);
        assertFalse(ProfileGiftDescription.merge(saved, full));
        full.attributes.add(new TL_stars.starGiftAttributeOriginalDetails());
        assertTrue(ProfileGiftDescription.merge(saved, full));
        assertSame(full.attributes.get(0), saved.gift.attributes.get(0));
        assertFalse(ProfileGiftDescription.merge(saved, full));
    }

    @Test public void ignoresDifferentGiftAndRefunds() {
        TL_stars.SavedStarGift saved = new TL_stars.TL_savedStarGift();
        saved.gift = gift(2);
        TL_stars.StarGift full = gift(1);
        full.attributes.add(new TL_stars.starGiftAttributeOriginalDetails());
        assertFalse(ProfileGiftDescription.merge(saved, full));
        saved.refunded = true;
        assertFalse(ProfileGiftDescription.needsDetails(saved));
    }

    @Test public void keepsExistingProfileCaption() {
        TL_stars.SavedStarGift saved = new TL_stars.TL_savedStarGift();
        saved.gift = gift(1);
        saved.message = new TLRPC.TL_textWithEntities();
        saved.message.text = "Happy birthday!";
        assertFalse(ProfileGiftDescription.needsDetails(saved));
    }
}
