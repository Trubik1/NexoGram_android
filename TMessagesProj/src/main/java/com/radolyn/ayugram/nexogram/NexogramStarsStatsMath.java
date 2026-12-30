package com.radolyn.ayugram.nexogram;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.Collections;
import java.util.EnumMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;

/**
 * Pure analytics aggregator for Nexogram "Stars Stats" (#1381).
 */
public final class NexogramStarsStatsMath {

    public enum Category {
        GIFT("Подарки"),
        REACTION("Реакции"),
        SUBSCRIPTION("Подписки"),
        PAID_MEDIA("Платное медиа / сообщения"),
        BOT_SERVICE("Боты и сервисы"),
        PREMIUM("Premium"),
        OTHER("Другое");

        public final String title;

        Category(String title) {
            this.title = title;
        }
    }

    public static final class Entry {
        public final long amount; // negative = spent, positive = received/refund
        public final int dateSec;
        public final Category category;
        public final boolean refund;

        public Entry(long amount, int dateSec, Category category, boolean refund) {
            this.amount = amount;
            this.dateSec = dateSec;
            this.category = category == null ? Category.OTHER : category;
            this.refund = refund;
        }
    }

    public static final class Summary {
        public final long totalSpent;
        public final long totalReceived;
        public final long totalRefunded;
        public final int transactionCount;
        public final Map<Category, Long> spentByCategory;
        public final Map<String, Long> spentByMonth; // yyyy-MM -> positive spent

        Summary(long totalSpent, long totalReceived, long totalRefunded, int count,
                Map<Category, Long> byCategory, Map<String, Long> byMonth) {
            this.totalSpent = totalSpent;
            this.totalReceived = totalReceived;
            this.totalRefunded = totalRefunded;
            this.transactionCount = count;
            this.spentByCategory = Collections.unmodifiableMap(byCategory);
            this.spentByMonth = Collections.unmodifiableMap(byMonth);
        }

        public List<Map.Entry<Category, Long>> topCategories() {
            List<Map.Entry<Category, Long>> list = new ArrayList<>(spentByCategory.entrySet());
            Collections.sort(list, (a, b) -> Long.compare(b.getValue(), a.getValue()));
            return list;
        }
    }

    private NexogramStarsStatsMath() {}

    public static Category classify(boolean gift, boolean reaction, boolean subscription,
                                    boolean paidMessage, boolean premiumGift, boolean botOrService) {
        if (gift) return Category.GIFT;
        if (reaction) return Category.REACTION;
        if (subscription) return Category.SUBSCRIPTION;
        if (premiumGift) return Category.PREMIUM;
        if (paidMessage) return Category.PAID_MEDIA;
        if (botOrService) return Category.BOT_SERVICE;
        return Category.OTHER;
    }

    public static String monthKey(int unixSec) {
        Calendar cal = Calendar.getInstance();
        cal.setTimeInMillis(unixSec * 1000L);
        return String.format(Locale.US, "%04d-%02d",
                cal.get(Calendar.YEAR), cal.get(Calendar.MONTH) + 1);
    }

    public static Summary aggregate(List<Entry> entries) {
        long spent = 0L;
        long received = 0L;
        long refunded = 0L;
        Map<Category, Long> byCat = new EnumMap<>(Category.class);
        Map<String, Long> byMonth = new TreeMap<>();

        if (entries != null) {
            for (Entry e : entries) {
                if (e == null) continue;
                if (e.refund && e.amount > 0) {
                    refunded += e.amount;
                } else if (e.amount > 0) {
                    received += e.amount;
                } else if (e.amount < 0) {
                    long s = -e.amount;
                    spent += s;
                    byCat.put(e.category, byCat.getOrDefault(e.category, 0L) + s);
                    String mk = monthKey(e.dateSec);
                    byMonth.put(mk, byMonth.getOrDefault(mk, 0L) + s);
                }
            }
        }
        return new Summary(spent, received, refunded, entries == null ? 0 : entries.size(), byCat, byMonth);
    }
}
