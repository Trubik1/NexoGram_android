package com.radolyn.ayugram.nexogram;

import org.junit.Test;

import static org.junit.Assert.*;

/**
 * TDD unit tests written BEFORE implementing NexogramFloorPriceLogic
 * and integrating floor price checks into StarGiftSheet & FragmentUsernameBottomSheet.
 */
public class NexogramFloorPriceTest {

    @Test
    public void giftPriceUpdatesRetainTheSameClickableMarketSpan() {
        CharSequence market = new StringBuilder("Маркет");
        for (String price : new String[]{"Проверка...", "125 TON", "Не удалось проверить"}) {
            CharSequence[] parts = NexogramFloorPriceLogic.giftRow(price, market);
            assertEquals(price + " Маркет", String.join("", parts));
            assertSame(market, parts[2]);
        }
    }


    @Test
    public void parseFragmentHtml_extractsForSaleTonAndUsdPrice() {
        String html = "<div class=\"tm-section-header-status tm-status-avail\">For sale</div>"
                + "<div class=\"table-cell-value tm-value icon-before icon-ton\">125</div>"
                + "<div class=\"table-cell-desc\">~$650</div>";

        NexogramFloorPriceLogic.FragmentPriceResult res = NexogramFloorPriceLogic.parseFragmentHtml(html);
        assertNotNull(res);
        assertEquals("В продаже", res.statusLabel);
        assertEquals("125 TON", res.tonFormatted);
        assertEquals("~$650", res.fiatFormatted);
        assertEquals("125 TON (~$650) • В продаже", res.toDisplayString());
    }

    @Test
    public void parseFragmentHtml_extractsOnAuctionMinimumBid() {
        String html = "<span class=\"tm-section-header-status tm-status-unavail\">On auction</span>"
                + "<div class=\"table-cell-value tm-value icon-before icon-ton\">1,250.5</div>"
                + "<div class=\"table-cell-desc\">&nbsp;~$6,490</div>";

        NexogramFloorPriceLogic.FragmentPriceResult res = NexogramFloorPriceLogic.parseFragmentHtml(html);
        assertNotNull(res);
        assertEquals("На аукционе", res.statusLabel);
        assertEquals("1,250.5 TON", res.tonFormatted);
        assertEquals("~$6,490", res.fiatFormatted);
    }

    @Test
    public void parseFragmentHtml_handlesTakenOrUnavailableWithoutPrice() {
        String html = "<span class=\"tm-section-header-status tm-status-taken\">Taken</span>";
        NexogramFloorPriceLogic.FragmentPriceResult res = NexogramFloorPriceLogic.parseFragmentHtml(html);
        assertNotNull(res);
        assertEquals("Занят", res.statusLabel);
        assertEquals("", res.tonFormatted);
        assertEquals("Не продаётся", res.toDisplayString());
    }

    @Test
    public void parseFragmentHtml_handlesNullAndMalformedHtmlSafely() {
        NexogramFloorPriceLogic.FragmentPriceResult empty = NexogramFloorPriceLogic.parseFragmentHtml("");
        assertNotNull(empty);
        assertEquals("Не удалось определить", empty.toDisplayString());

        NexogramFloorPriceLogic.FragmentPriceResult nul = NexogramFloorPriceLogic.parseFragmentHtml(null);
        assertNotNull(nul);
        assertEquals("Не удалось определить", nul.toDisplayString());
    }

    @Test
    public void formatGiftFloor_formatsStarsAndTonCleanly() {
        assertEquals("от 450 ★ (1.85 TON)", NexogramFloorPriceLogic.formatGiftFloor(450L, 1_850_000_000L));
        assertEquals("от 1 200 ★", NexogramFloorPriceLogic.formatGiftFloor(1200L, 0L));
        assertEquals("от 2.50 TON", NexogramFloorPriceLogic.formatGiftFloor(0L, 2_500_000_000L));
        assertEquals("Нет лотов на маркете", NexogramFloorPriceLogic.formatGiftFloor(0L, 0L));
    }

    @Test
    public void cacheTtl_expiresAfterFiveMinutes() {
        long now = 1_800_000_000_000L;
        assertTrue(NexogramFloorPriceLogic.isCacheValid(now - 60_000L, now));
        assertFalse(NexogramFloorPriceLogic.isCacheValid(now - 301_000L, now));
        assertFalse(NexogramFloorPriceLogic.isCacheValid(0L, now));
    }

    @Test
    public void buildFragmentUrl_sanitizesUsernameAndPhone() {
        assertEquals("https://fragment.com/username/plackys",
                NexogramFloorPriceLogic.buildFragmentUrl(true, "@plackys"));
        assertEquals("https://fragment.com/number/88801234567",
                NexogramFloorPriceLogic.buildFragmentUrl(false, "+888 0123 4567"));
        assertNull(NexogramFloorPriceLogic.buildFragmentUrl(true, "   "));
    }
}
