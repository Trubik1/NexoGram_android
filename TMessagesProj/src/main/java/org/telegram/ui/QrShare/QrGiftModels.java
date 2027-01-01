package org.telegram.ui.QrShare;

import com.radolyn.ayugram.nexogram.NexogramQrGiftPages;

import org.telegram.tgnet.TLMethod;
import org.telegram.tgnet.TLObject;
import org.telegram.tgnet.TLRPC;
import org.telegram.tgnet.tl.TL_stars;
import org.telegram.tlgen.*;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;

/** QR-only model decorations. Never alter a cached Telegram gift or pretend it is a saved collectible. */
final class QrGiftModels {
    private QrGiftModels() {}

    static boolean hasModels(TL_stars.StarGift gift) {
        return gift != null && gift.id != 0 && !(gift instanceof TL_stars.TL_starGiftUnique)
                && !(gift instanceof Variant)
                && (gift.can_upgrade || gift.upgrade_variants > 0 || gift.upgrade_stars > 0
                    || gift.availability_resale > 0 || gift.resell_min_stars > 0 || gift.auction
                    || gift.limited && gift.title != null && !gift.title.isEmpty());
    }

    /** The model attribute supplies getDocument(). Plain gifts otherwise prefer their base sticker. */
    static final class Variant extends TL_stars.StarGift {
        Variant(long collection, TLGen_StarGiftAttribute_starGiftAttributeModel model) {
            id = collection;
            gift_id = collection;
            title = model.name;
            attributes.add(model);
        }
    }

    static boolean sameGift(TL_stars.StarGift first, TL_stars.StarGift second) {
        if (first == null || second == null || first.id != second.id) return false;
        if ((first instanceof TL_stars.TL_starGiftUnique) != (second instanceof TL_stars.TL_starGiftUnique)) return false;
        if ((first instanceof Variant) != (second instanceof Variant)) return false;
        TLRPC.Document a = first.getDocument(), b = second.getDocument();
        return a == b || a != null && b != null && a.id == b.id;
    }

    static String key(TL_stars.StarGift gift) {
        if (gift instanceof Variant) return "#" + gift.id + ":" + gift.getDocument().id;
        return gift.slug == null || gift.slug.isEmpty() ? "#" + gift.id : gift.slug;
    }

    /** Old #id and exact slugs are left to the existing restore path. */
    static final class Ref {
        final long collection, document;
        Ref(long collection, long document) {
            this.collection = collection;
            this.document = document;
        }
    }

    static Ref parse(String value) {
        if (value == null || !value.startsWith("#")) return null;
        int split = value.indexOf(':');
        if (split <= 1 || split >= value.length() - 1) return null;
        try {
            long id = Long.parseLong(value.substring(1, split));
            long doc = Long.parseLong(value.substring(split + 1));
            return id == 0 || doc == 0 ? null : new Ref(id, doc);
        } catch (NumberFormatException e) {
            return null;
        }
    }

    static TLMethod<?> marketRequest(NexogramQrGiftPages pages) {
        List<Long> ids = pages.ids();
        if (ids.isEmpty()) throw new IllegalStateException("No collections to load");
        if (ids.size() == 1) {
            TLMethod_payments_getResaleStarGifts request = new TLMethod_payments_getResaleStarGifts();
            request.gift_id = ids.get(0);
            request.offset = pages.offset();
            request.limit = 15;
            return request;
        }
        TLMethod_payments_getResaleStarGiftsMerged request = new TLMethod_payments_getResaleStarGiftsMerged();
        request.gift_ids.addAll(ids);
        request.offset = pages.offset();
        request.limit = 15;
        return request;
    }

    static TLMethod<?> modelRequest(long giftId, int attempt) {
        if (attempt == 0) {
            TLMethod_payments_getStarGiftUpgradeAttributes req = new TLMethod_payments_getStarGiftUpgradeAttributes();
            req.gift_id = giftId;
            return req;
        }
        if (attempt == 1) {
            // The first page with hash zero includes the collection's full set of market attributes.
            TLMethod_payments_getResaleStarGifts req = new TLMethod_payments_getResaleStarGifts();
            req.gift_id = giftId;
            req.flags |= 1;
            req.attributes_hash = 0;
            req.offset = "";
            req.limit = 15;
            return req;
        }
        if (attempt == 2) {
            TLMethod_payments_getStarGiftUpgradePreview req = new TLMethod_payments_getStarGiftUpgradePreview();
            req.gift_id = giftId;
            return req;
        }
        return null;
    }

    static final class Results {
        final long collection;
        private final LinkedHashMap<Long, Variant> variants = new LinkedHashMap<>();
        boolean partial;

        Results(long collection) { this.collection = collection; }

        boolean isEmpty() { return variants.isEmpty(); }
        ArrayList<Variant> list() { return new ArrayList<>(variants.values()); }
        Variant find(long doc) { return variants.get(doc); }

        void collect(TLObject response) {
            if (response instanceof TL_stars.starGiftUpgradeAttributes) {
                addAll(((TL_stars.starGiftUpgradeAttributes) response).attributes);
            } else if (response instanceof TL_stars.resaleStarGifts) {
                TL_stars.resaleStarGifts resale = (TL_stars.resaleStarGifts) response;
                addAll(resale.attributes);
                partial = variants.isEmpty();
                for (TL_stars.StarGift gift : resale.gifts) {
                    if (gift != null && gift.gift_id == collection) addAll(gift.attributes);
                }
            } else if (response instanceof TLGen_payments_StarGiftUpgradePreview) {
                addAll(((TLGen_payments_StarGiftUpgradePreview) response).sample_attributes);
                partial = true;
            }
        }

        private void addAll(List<TLGen_StarGiftAttribute> attributes) {
            if (attributes == null) return;
            for (TLGen_StarGiftAttribute attr : attributes) {
                if (!(attr instanceof TLGen_StarGiftAttribute_starGiftAttributeModel)) continue;
                TLGen_StarGiftAttribute_starGiftAttributeModel model = (TLGen_StarGiftAttribute_starGiftAttributeModel) attr;
                if (model.document == null || model.document.id == 0
                        || model.document instanceof TLRPC.TL_documentEmpty) continue;
                if (!variants.containsKey(model.document.id)) {
                    variants.put(model.document.id, new Variant(collection, model));
                }
            }
        }
    }
}
