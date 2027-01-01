package com.radolyn.ayugram.nexogram;

import org.junit.Test;
import org.telegram.tgnet.TLRPC;
import org.telegram.tgnet.tl.TL_stars;
import org.telegram.tlgen.*;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

public class NexogramGiftCaptionLogicTest {

    @Test
    public void returnsNullWhenDisabledOrRefundedOrEmpty() {
        TLGen_SavedStarGift saved = new TLGen_SavedStarGift_savedStarGift();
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
        TLGen_SavedStarGift saved = new TLGen_SavedStarGift_savedStarGift();
        saved.message = new TLRPC.TL_textWithEntities();
        saved.message.text = "Привет,\nот всего сердца!  ";

        saved.gift = new TL_stars.TL_starGiftUnique();
        TLGen_StarGiftAttribute_starGiftAttributeOriginalDetails orig = new TLGen_StarGiftAttribute_starGiftAttributeOriginalDetails();
        orig.message = new TLRPC.TL_textWithEntities();
        orig.message.text = "Старая подпись";
        saved.gift.attributes.add(orig);

        assertEquals("Привет, от всего сердца!", NexogramGiftCaptionLogic.resolveCaption(saved, true));
    }

    @Test
    public void fallsBackToOriginalDetailsForUniqueCollectible() {
        TLGen_SavedStarGift saved = new TLGen_SavedStarGift_savedStarGift();
        saved.gift = new TL_stars.TL_starGiftUnique();
        TLGen_StarGiftAttribute_starGiftAttributeOriginalDetails orig = new TLGen_StarGiftAttribute_starGiftAttributeOriginalDetails();
        orig.message = new TLRPC.TL_textWithEntities();
        orig.message.text = "Памятный подарок";
        saved.gift.attributes.add(orig);

        assertEquals("Памятный подарок", NexogramGiftCaptionLogic.resolveCaption(saved, true));
    }

    private static TLRPC.TL_messageEntityCustomEmoji emoji(int offset, int length, long id) {
        TLRPC.TL_messageEntityCustomEmoji emoji = new TLRPC.TL_messageEntityCustomEmoji();
        emoji.offset = offset;
        emoji.length = length;
        emoji.document_id = id;
        return emoji;
    }

    private static TLGen_SavedStarGift withOriginal(String value) {
        TLGen_SavedStarGift saved = new TLGen_SavedStarGift_savedStarGift();
        saved.gift = new TL_stars.TL_starGiftUnique();
        TLGen_StarGiftAttribute_starGiftAttributeOriginalDetails original = new TLGen_StarGiftAttribute_starGiftAttributeOriginalDetails();
        original.message = new TLRPC.TL_textWithEntities();
        original.message.text = value;
        original.message.entities.add(emoji(value.indexOf("💎"), 2, 9_000_000_010L));
        saved.gift.attributes.add(original);
        return saved;
    }

    @Test public void customEmojiSurvivesTrimmingNewlinesAndAdjacentSurrogatePairs() {
        TLGen_SavedStarGift saved = new TLGen_SavedStarGift_savedStarGift();
        saved.message = new TLRPC.TL_textWithEntities();
        saved.message.text = "  🎁\n💎🌊  ";
        TLRPC.TL_messageEntityCustomEmoji gem = emoji(5, 2, 9_000_000_011L);
        saved.message.entities.add(gem);
        saved.message.entities.add(emoji(7, 2, 9_000_000_012L));
        TLRPC.TL_textWithEntities preview = NexogramGiftCaptionLogic.preview(saved, true);
        assertEquals("🎁 💎🌊", preview.text);
        assertEquals(2, preview.entities.size());
        TLRPC.TL_messageEntityCustomEmoji first = (TLRPC.TL_messageEntityCustomEmoji) preview.entities.get(0);
        assertEquals(3, first.offset);
        assertEquals(5, preview.entities.get(1).offset);
        assertEquals("💎", preview.text.substring(first.offset, first.offset + first.length));
        assertEquals(gem.document_id, first.document_id);
        assertEquals(5, gem.offset);
        assertEquals("  🎁\n💎🌊  ", saved.message.text);
    }

    @Test public void collectibleOriginalRetainsTheDocument() {
        TLGen_SavedStarGift saved = withOriginal("💎");
        TLRPC.TL_textWithEntities preview = NexogramGiftCaptionLogic.preview(saved, true);
        assertEquals(9_000_000_010L, ((TLRPC.TL_messageEntityCustomEmoji) preview.entities.get(0)).document_id);
        assertNull(NexogramGiftCaptionLogic.preview(saved, false));
        saved.refunded = true;
        assertNull(NexogramGiftCaptionLogic.preview(saved, true));
    }

    @Test public void missingEmojiCanBeRecoveredOnlyForTheSameCaption() {
        TLGen_SavedStarGift saved = withOriginal("Тебе 💎");
        saved.message = new TLRPC.TL_textWithEntities();
        saved.message.text = "Вам 💎";
        assertEquals(0, NexogramGiftCaptionLogic.preview(saved, true).entities.size());
        saved.message.text = "Тебе 💎";
        saved.message.entities.add(new TLRPC.TL_messageEntityBold());
        assertEquals(2, NexogramGiftCaptionLogic.message(saved).entities.size());
        assertEquals(1, saved.message.entities.size());
        TLRPC.TL_textWithEntities preview = NexogramGiftCaptionLogic.preview(saved, true);
        assertEquals(1, preview.entities.size());
        assertEquals(9_000_000_010L, ((TLRPC.TL_messageEntityCustomEmoji) preview.entities.get(0)).document_id);
        saved.message.entities.add(emoji(5, 2, 101));
        preview = NexogramGiftCaptionLogic.preview(saved, true);
        assertEquals(1, preview.entities.size());
        assertEquals(101, ((TLRPC.TL_messageEntityCustomEmoji) preview.entities.get(0)).document_id);
    }

    @Test public void ignoresBrokenRangesButKeepsFallbackUnicode() {
        TLGen_SavedStarGift saved = new TLGen_SavedStarGift_savedStarGift();
        saved.message = new TLRPC.TL_textWithEntities();
        saved.message.text = "💎";
        saved.message.entities.add(emoji(-1, 2, 1));
        saved.message.entities.add(emoji(0, 1, 2));
        saved.message.entities.add(emoji(1, 1, 3));
        saved.message.entities.add(emoji(1, Integer.MAX_VALUE, 4));
        saved.message.entities.add(emoji(0, 2, 0));
        TLRPC.TL_textWithEntities preview = NexogramGiftCaptionLogic.preview(saved, true);
        assertEquals("💎", preview.text);
        assertEquals(0, preview.entities.size());
    }
}
