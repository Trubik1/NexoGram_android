package com.radolyn.ayugram.nexogram;

import org.junit.Test;
import java.util.Arrays;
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
}
