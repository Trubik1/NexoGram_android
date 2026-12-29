package com.radolyn.ayugram.nexogram;

import org.junit.Test;
import org.telegram.tgnet.TLRPC;
import org.telegram.tgnet.tl.TL_stars;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

public class NexogramGiftCaptionLogicTest {

    @Test
    public void returnsNullWhenDisabledOrRefundedOrEmpty() {
        TL_stars.SavedStarGift saved = new TL_stars.TL_savedStarGift();
        saved.message = new TLRPC.TL_textWithEntities();
        saved.message.text = "С днём рождения!";

        assertNull(NexogramGiftCaptionLogic.resolveCaption(null, true));
        assertNull(NexogramGiftCaptionLogic.resolveCaption(saved, false));

        saved.refunded = true;
        assertNull(NexogramGiftCaptionLogic.resolveCaption(saved, true));

        saved.refunded = false;
        saved.message.text = "   \n  ";
        assertNull(NexogramGiftCaptionLogic.resolveCaption(saved, true));
    }

    @Test
    public void prefersDirectMessageAndNormalizesNewlines() {
        TL_stars.SavedStarGift saved = new TL_stars.TL_savedStarGift();
        saved.message = new TLRPC.TL_textWithEntities();
        saved.message.text = "Привет,\nот всего сердца!  ";

        saved.gift = new TL_stars.TL_starGiftUnique();
        TL_stars.starGiftAttributeOriginalDetails orig = new TL_stars.starGiftAttributeOriginalDetails();
        orig.message = new TLRPC.TL_textWithEntities();
        orig.message.text = "Старая подпись";
        saved.gift.attributes.add(orig);

        assertEquals("Привет, от всего сердца!", NexogramGiftCaptionLogic.resolveCaption(saved, true));
    }

    @Test
    public void fallsBackToOriginalDetailsForUniqueCollectible() {
        TL_stars.SavedStarGift saved = new TL_stars.TL_savedStarGift();
        saved.gift = new TL_stars.TL_starGiftUnique();
        TL_stars.starGiftAttributeOriginalDetails orig = new TL_stars.starGiftAttributeOriginalDetails();
        orig.message = new TLRPC.TL_textWithEntities();
        orig.message.text = "Памятный подарок";
        saved.gift.attributes.add(orig);

        assertEquals("Памятный подарок", NexogramGiftCaptionLogic.resolveCaption(saved, true));
    }
}
