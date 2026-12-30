package org.telegram.ui.QrShare;

import com.radolyn.ayugram.nexogram.NexogramQrGiftPages;

import org.junit.Test;
import org.telegram.tgnet.TLRPC;
import org.telegram.tgnet.tl.TL_stars;

import java.util.Arrays;

import static org.junit.Assert.*;

public class QrGiftModelsTest {
    static TL_stars.starGiftAttributeModel model(long doc, String name) {
        TL_stars.starGiftAttributeModel attr = new TL_stars.starGiftAttributeModel();
        attr.document = new TLRPC.TL_document();
        attr.document.id = doc;
        attr.name = name;
        return attr;
    }

    @Test public void giftWithNoResaleListingsMayStillHaveModels() {
        TL_stars.TL_starGift gift = new TL_stars.TL_starGift();
        gift.id = 42;
        assertFalse(QrGiftModels.hasModels(gift));
        gift.can_upgrade = true;
        assertTrue(QrGiftModels.hasModels(gift));
        gift.can_upgrade = false;
        gift.upgrade_variants = 6;
        assertTrue(QrGiftModels.hasModels(gift));
        gift.upgrade_variants = 0;
        gift.sold_out = gift.limited = true;
        gift.title = "Gift";
        assertTrue(QrGiftModels.hasModels(gift));
        TL_stars.TL_starGiftUnique existing = new TL_stars.TL_starGiftUnique();
        existing.id = 42;
        existing.availability_resale = 5;
        assertFalse(QrGiftModels.hasModels(existing));
    }

    @Test public void modelDocumentSurvivesReopeningAndNeverBecomesAnOwnedGift() {
        TL_stars.TL_starGift original = new TL_stars.TL_starGift();
        original.id = 42;
        original.sticker = model(76, "Base").document;
        TL_stars.starGiftUpgradeAttributes data = new TL_stars.starGiftUpgradeAttributes();
        data.attributes.add(model(10, "Blue"));
        data.attributes.add(new TL_stars.starGiftAttributePattern());
        data.attributes.add(new TL_stars.starGiftAttributeBackdrop());
        data.attributes.add(model(-11, "Red"));
        data.attributes.add(model(10, "Duplicate"));
        data.attributes.add(model(0, "Invalid"));
        data.attributes.add(new TL_stars.starGiftAttributeModel());
        QrGiftModels.Results results = new QrGiftModels.Results(original.id);
        results.collect(data);
        assertEquals(2, results.list().size());
        TL_stars.StarGift red = results.find(-11);
        assertFalse(red instanceof TL_stars.TL_starGiftUnique);
        assertEquals("Blue", results.list().get(0).title);
        assertEquals("Red", red.title);
        assertEquals(-11, red.getDocument().id);
        assertEquals(76, original.getDocument().id);
        assertEquals(0, original.attributes.size());
        assertEquals("#42", QrGiftModels.key(original));
        assertEquals("#42:-11", QrGiftModels.key(red));
        QrGiftModels.Ref ref = QrGiftModels.parse(QrGiftModels.key(red));
        assertEquals(42, ref.collection);
        QrGiftModels.Results reloaded = new QrGiftModels.Results(ref.collection);
        reloaded.collect(data);
        assertTrue(QrGiftModels.sameGift(red, reloaded.find(ref.document)));
        assertFalse(QrGiftModels.sameGift(red, results.find(10)));
        assertFalse(QrGiftModels.sameGift(red, original));
        assertFalse(QrGiftModels.sameGift(red, null));
    }

    @Test public void malformedKeysNeverOpenAnotherCollection() {
        for (String key : new String[]{null, "", "#42", "PlushPepe-123", "#0:7", "#3:0",
                "#42:", "#:5", "#4:3:2", "#99:zz", "#3:111222333444555666777888999"}) {
            assertNull(key, QrGiftModels.parse(key));
        }
        TL_stars.TL_starGiftUnique gift = new TL_stars.TL_starGiftUnique();
        gift.slug = "PlushPepe-123";
        assertEquals(gift.slug, QrGiftModels.key(gift));
    }

    @Test public void modelLookupsTryFullAttributesThenMarketThenPreview() {
        assertEquals(7, ((TL_stars.getStarGiftUpgradeAttributes) QrGiftModels.modelRequest(7, 0)).gift_id);
        TL_stars.getResaleStarGifts req = (TL_stars.getResaleStarGifts) QrGiftModels.modelRequest(7, 1);
        assertEquals(7, req.gift_id);
        assertEquals(1, req.flags & 1);
        assertEquals(0, req.attributes_hash);
        assertEquals("", req.offset);
        assertEquals(7, ((TL_stars.getStarGiftUpgradePreview) QrGiftModels.modelRequest(7, 2)).gift_id);
        assertNull(QrGiftModels.modelRequest(7, 3));
    }

    @Test public void marketAndSamplesOnlyKeepTheRequestedCollectionAndValidDocuments() {
        TL_stars.resaleStarGifts market = new TL_stars.resaleStarGifts();
        for (long id : new long[]{7, 7, 8}) {
            TL_stars.TL_starGiftUnique gift = new TL_stars.TL_starGiftUnique();
            gift.gift_id = id;
            gift.attributes.add(model(id + 100, "Gift " + id));
            market.gifts.add(gift);
        }
        QrGiftModels.Results results = new QrGiftModels.Results(7);
        results.collect(market);
        assertTrue(results.partial);
        assertNotNull(results.find(107));
        assertNull(results.find(108));
        TL_stars.starGiftUpgradePreview preview = new TL_stars.starGiftUpgradePreview();
        preview.sample_attributes.add(model(107, "Another"));
        preview.sample_attributes.add(model(111, "New"));
        results.collect(preview);
        assertEquals(2, results.list().size());
        assertEquals("Gift 7", results.find(107).title);
        market.attributes.add(model(202, "Not listed"));
        QrGiftModels.Results full = new QrGiftModels.Results(7);
        full.collect(market);
        assertNotNull(full.find(202));
        assertFalse(full.partial);
    }

    @Test public void marketUsesOnlyTheBoundedCurrentBatchAndFallsBackToSingleId() {
        NexogramQrGiftPages pages = new NexogramQrGiftPages(Arrays.asList(12L, 15L, 16L), 2);
        TL_stars.getResaleStarGiftsMerged group = (TL_stars.getResaleStarGiftsMerged) QrGiftModels.marketRequest(pages);
        assertEquals(Arrays.asList(12L, 15L), group.gift_ids);
        assertEquals("", group.offset);
        pages.useSingleCollections();
        TL_stars.getResaleStarGifts one = (TL_stars.getResaleStarGifts) QrGiftModels.marketRequest(pages);
        assertEquals(12, one.gift_id);
        assertEquals("", one.offset);
        assertEquals(15, one.limit);
    }
}
