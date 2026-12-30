package com.radolyn.ayugram.nexogram;

import org.junit.Test;
import java.math.BigDecimal;
import java.util.Arrays;
import com.radolyn.ayugram.nexogram.NexogramStarsStatsMath.Pages;
import java.util.List;
import com.radolyn.ayugram.nexogram.NexogramStarsStatsMath.Category;
import com.radolyn.ayugram.nexogram.NexogramStarsStatsMath.Entry;
import com.radolyn.ayugram.nexogram.NexogramStarsStatsMath.Summary;
import static org.junit.Assert.*;

public class NexogramStarsStatsMathTest {
    @Test public void classifiesTransactionsAccurately() {
        assertEquals(Category.GIFT, NexogramStarsStatsMath.classify(true, false, false, false, false, false));
        assertEquals(Category.REACTION, NexogramStarsStatsMath.classify(false, true, false, false, false, false));
        assertEquals(Category.SUBSCRIPTION, NexogramStarsStatsMath.classify(false, false, true, false, false, false));
        assertEquals(Category.PREMIUM, NexogramStarsStatsMath.classify(false, false, false, false, true, false));
        assertEquals(Category.PAID_MEDIA, NexogramStarsStatsMath.classify(false, false, false, true, false, false));
        assertEquals(Category.BOT_SERVICE, NexogramStarsStatsMath.classify(false, false, false, false, false, true));
        assertEquals(Category.OTHER, NexogramStarsStatsMath.classify(false, false, false, false, false, false));
    }

    @Test public void aggregatesSpentReceivedRefundsAndMonthlyTotals() {
        List<Entry> entries = Arrays.asList(
                new Entry(-150, 1_765_000_000, Category.GIFT, false),
                new Entry(-50, 1_765_086_400, Category.REACTION, false),
                new Entry(-100, 1_767_500_000, Category.GIFT, false),
                new Entry(500, 1_765_000_000, Category.OTHER, false),
                new Entry(25, 1_765_000_000, Category.GIFT, true)
        );
        Summary s = NexogramStarsStatsMath.aggregate(entries);
        assertEquals(300, s.totalSpent);
        assertEquals(500, s.totalReceived);
        assertEquals(25, s.totalRefunded);
        assertEquals(5, s.transactionCount);
        assertEquals(Category.GIFT, s.topCategories().get(0).getKey());
        assertEquals(Long.valueOf(250), s.spentByCategory.get(Category.GIFT));
        assertEquals(Long.valueOf(50), s.spentByCategory.get(Category.REACTION));
        assertEquals(2, s.spentByMonth.size());
    }

    @Test public void showsRussianMonthsAndSortsDecemberAcrossNewYear() {
        assertEquals("Дек 2026", NexogramStarsStatsMath.monthLabel("2026-12"));
        assertEquals("Янв 2027", NexogramStarsStatsMath.monthLabel("2027-01"));
        assertEquals("Май 2026", NexogramStarsStatsMath.monthLabel("2026-05"));
        for (String invalid : new String[]{null, "", "2026-00", "2026-13", "2026-1", "199x-12", "2026-ab"}) {
            assertEquals("", NexogramStarsStatsMath.monthLabel(invalid));
        }
        Summary s = NexogramStarsStatsMath.aggregate(Arrays.asList(
                new Entry(-1, 1_798_000_000, Category.GIFT, false),
                new Entry(-1, 1_800_000_000, Category.GIFT, false)));
        assertEquals(Arrays.asList("2027-01", "2026-12"), new java.util.ArrayList<>(s.spentByMonth.keySet()));
    }

    @Test public void noHistoryAndIncomeOnlyHaveNoExpenseBars() {
        for (List<Entry> entries : Arrays.asList(null, java.util.Collections.<Entry>emptyList(),
                java.util.Collections.<Entry>singletonList(null))) {
            Summary s = NexogramStarsStatsMath.aggregate(entries);
            assertEquals(0, s.transactionCount);
            assertTrue(s.topCategories().isEmpty());
            assertTrue(s.spentByMonth.isEmpty());
        }
        Summary s = NexogramStarsStatsMath.aggregate(Arrays.asList(
                new Entry(100, 1, null, false), null, new Entry(30, 2, null, true)));
        assertEquals(2, s.transactionCount);
        assertEquals(100, s.totalReceived);
        assertEquals(30, s.totalRefunded);
        assertTrue(s.topCategories().isEmpty());
    }

    @Test public void categoryDrillDownMatchesItsBarAndKeepsFractionalStars() {
        List<Entry> events = Arrays.asList(
                new Entry(0, -250_000_000, 1, Category.GIFT, false),
                new Entry(-1, -125_000_000, 2, Category.GIFT, false),
                new Entry(3, 100_000_000, 3, Category.GIFT, true),
                new Entry(10, 4, Category.GIFT, false),
                new Entry(-4, 5, Category.REACTION, false));
        Summary summary = NexogramStarsStatsMath.aggregate(events);
        BigDecimal details = BigDecimal.ZERO;
        for (Entry entry : events) if (entry.isExpense(Category.GIFT)) details = details.subtract(entry.amount);
        assertEquals(0, new BigDecimal("1.375").compareTo(details));
        assertEquals(details, summary.categoryTotals.get(Category.GIFT));
        assertEquals(0, new BigDecimal("5.375").compareTo(summary.spent));
        assertEquals(0, new BigDecimal("3.1").compareTo(summary.refunded));
        assertEquals(Category.REACTION, summary.topCategories().get(0).getKey());
        assertEquals(Category.PREMIUM, NexogramStarsStatsMath.classify(true, false, false, false, true, false));
    }

    @Test public void barsUseAClampedFractionOfTheActualTrack() {
        assertEquals(0.25f, NexogramStarsStatsMath.fraction(new BigDecimal("0.5"), new BigDecimal("2")), 0f);
        assertEquals(1f, NexogramStarsStatsMath.fraction(BigDecimal.TEN, BigDecimal.ONE), 0f);
        assertEquals(0f, NexogramStarsStatsMath.fraction(BigDecimal.TEN, BigDecimal.ZERO), 0f);
        assertEquals(0f, NexogramStarsStatsMath.fraction(BigDecimal.ZERO, BigDecimal.TEN), 0f);
    }

    @Test public void pageBoundariesAndRetriesDoNotDuplicateTransactionsOrLoseRefunds() {
        Pages pages = new Pages();
        assertEquals("", pages.offset());
        assertTrue(pages.include("42", false));
        assertTrue(pages.advance(true, "opaque-1"));
        assertFalse(pages.include("42", false));
        assertTrue(pages.include("42", true));
        assertFalse(pages.include("42", true));
        assertTrue(pages.include(null, false));
        assertTrue(pages.include("", false));
        pages.beginBatch(); // retry without committing a failed page
        assertEquals("opaque-1", pages.offset());
        assertTrue(pages.advance(true, "opaque-2"));
        assertFalse(pages.advance(true, "opaque-1"));
        assertTrue(pages.repeated());
        assertFalse(pages.hasMore());
    }

    @Test public void emptyPagesWithNextCursorAreFollowedAndBatchCanContinue() {
        Pages pages = new Pages();
        for (int i = 0; i < Pages.BATCH_SIZE; i++) {
            assertEquals(i < Pages.BATCH_SIZE - 1, pages.advance(true, "page" + i));
        }
        assertTrue(pages.hasMore());
        assertFalse(pages.repeated());
        pages.beginBatch();
        assertTrue(pages.advance(true, "next"));
        assertFalse(pages.advance(false, "stale"));
        assertFalse(pages.hasMore());
        assertFalse(pages.repeated());
        assertFalse(new Pages().advance(true, null));
        assertFalse(new Pages().advance(true, ""));
    }
}
