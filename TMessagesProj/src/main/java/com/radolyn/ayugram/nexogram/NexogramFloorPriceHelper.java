package com.radolyn.ayugram.nexogram;

import android.text.TextUtils;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.Utilities;
import org.telegram.tgnet.ConnectionsManager;
import org.telegram.tgnet.tl.TL_stars;
import org.telegram.tlgen.TLMethod_payments_getResaleStarGifts;
import org.telegram.ui.Stars.StarsController;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Fetches and caches (5-min TTL) floor prices for:
 * 1) Collectible NFT Star Gifts via native TL_stars.getResaleStarGifts (sort_by_price = true, limit = 1)
 * 2) Collectible Fragment usernames & anonymous numbers via fragment.com HTML parsing
 */
public final class NexogramFloorPriceHelper {

    private static final class CacheEntry {
        final String display;
        final long fetchedAtMs;

        CacheEntry(String display, long fetchedAtMs) {
            this.display = display;
            this.fetchedAtMs = fetchedAtMs;
        }
    }

    private static final ConcurrentHashMap<Long, CacheEntry> GIFT_FLOOR_CACHE = new ConcurrentHashMap<>();
    private static final ConcurrentHashMap<String, CacheEntry> FRAGMENT_FLOOR_CACHE = new ConcurrentHashMap<>();

    private NexogramFloorPriceHelper() {
    }

    public static void fetchGiftFloorPrice(int account, long giftId, Utilities.Callback<String> callback) {
        if (callback == null) return;
        if (giftId <= 0L) {
            AndroidUtilities.runOnUIThread(() -> callback.run("Нет данных"));
            return;
        }
        long now = System.currentTimeMillis();
        CacheEntry cached = GIFT_FLOOR_CACHE.get(giftId);
        if (cached != null && NexogramFloorPriceLogic.isCacheValid(cached.fetchedAtMs, now)) {
            AndroidUtilities.runOnUIThread(() -> callback.run(cached.display));
            return;
        }

        TLMethod_payments_getResaleStarGifts req = new TLMethod_payments_getResaleStarGifts();
        req.gift_id = giftId;
        req.offset = "";
        req.limit = 1;
        req.sort_by_price = true;
        req.flags |= 1;
        req.attributes_hash = 0;

        ConnectionsManager.getInstance(account).sendRequest(req, (res, err) -> {
            String resultText = "Не удалось проверить";
            if (res instanceof TL_stars.resaleStarGifts) {
                TL_stars.resaleStarGifts list = (TL_stars.resaleStarGifts) res;
                long minStars = 0L;
                long minNanoTon = 0L;
                if (list.gifts != null && !list.gifts.isEmpty()) {
                    TL_stars.StarGift first = list.gifts.get(0);
                    if (first instanceof TL_stars.TL_starGiftUnique) {
                        TL_stars.TL_starGiftUnique ug = (TL_stars.TL_starGiftUnique) first;
                        if (ug.resell_amount != null) {
                            for (TL_stars.StarsAmount sa : ug.resell_amount) {
                                if (sa instanceof TL_stars.TL_starsAmount && sa.amount > 0) {
                                    if (minStars == 0L || sa.amount < minStars) {
                                        minStars = sa.amount;
                                    }
                                } else if (sa instanceof TL_stars.TL_starsTonAmount && sa.amount > 0) {
                                    if (minNanoTon == 0L || sa.amount < minNanoTon) {
                                        minNanoTon = sa.amount;
                                    }
                                }
                            }
                        }
                    }
                }
                resultText = NexogramFloorPriceLogic.formatGiftFloor(minStars, minNanoTon);
                GIFT_FLOOR_CACHE.put(giftId, new CacheEntry(resultText, System.currentTimeMillis()));
            }
            final String out = resultText;
            AndroidUtilities.runOnUIThread(() -> callback.run(out));
        });
    }

    public static void fetchFragmentFloorPrice(boolean isUsername, String nameOrPhone, Utilities.Callback<String> callback) {
        if (callback == null) return;
        final String url = NexogramFloorPriceLogic.buildFragmentUrl(isUsername, nameOrPhone);
        if (TextUtils.isEmpty(url)) {
            AndroidUtilities.runOnUIThread(() -> callback.run("Не удалось определить"));
            return;
        }
        long now = System.currentTimeMillis();
        CacheEntry cached = FRAGMENT_FLOOR_CACHE.get(url);
        if (cached != null && NexogramFloorPriceLogic.isCacheValid(cached.fetchedAtMs, now)) {
            AndroidUtilities.runOnUIThread(() -> callback.run(cached.display));
            return;
        }

        new Thread(() -> {
            String display = "Не удалось проверить";
            HttpURLConnection conn = null;
            try {
                conn = (HttpURLConnection) new URL(url).openConnection();
                conn.setRequestMethod("GET");
                conn.setInstanceFollowRedirects(true);
                conn.setConnectTimeout(8000);
                conn.setReadTimeout(10000);
                conn.setRequestProperty("User-Agent", "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 Chrome/125.0 Mobile Safari/537.36");
                int code = conn.getResponseCode();
                if (code >= 200 && code < 300) {
                    try (InputStream is = conn.getInputStream(); ByteArrayOutputStream os = new ByteArrayOutputStream()) {
                        byte[] buf = new byte[8192];
                        int r;
                        int total = 0;
                        while ((r = is.read(buf)) != -1 && total < 262_144) {
                            os.write(buf, 0, r);
                            total += r;
                        }
                        String html = new String(os.toByteArray(), StandardCharsets.UTF_8);
                        NexogramFloorPriceLogic.FragmentPriceResult parsed = NexogramFloorPriceLogic.parseFragmentHtml(html);
                        display = parsed.toDisplayString();
                        FRAGMENT_FLOOR_CACHE.put(url, new CacheEntry(display, System.currentTimeMillis()));
                    }
                }
            } catch (Throwable ignored) {
            } finally {
                if (conn != null) conn.disconnect();
            }
            final String out = display;
            AndroidUtilities.runOnUIThread(() -> callback.run(out));
        }, "NexogramFragmentFloor").start();
    }
}
