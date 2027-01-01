package com.radolyn.ayugram.nexogram;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Collections;
import java.util.EnumMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

/** Calculations and paging for the account's own Stars history. */
public final class NexogramStarsStatsMath {
    private static final String[] MONTHS = {
            "Янв", "Фев", "Мар", "Апр", "Май", "Июн", "Июл", "Авг", "Сен", "Окт", "Ноя", "Дек"
    };

    public enum Category { GIFT, REACTION, SUBSCRIPTION, PAID_MEDIA, BOT_SERVICE, PREMIUM, OTHER }

    public static final class Entry {
        public final BigDecimal amount;
        public final int dateSec;
        public final Category category;
        public final boolean refund;

        public Entry(long stars, int dateSec, Category category, boolean refund) {
            this(stars, 0, dateSec, category, refund);
        }

        public Entry(long stars, int nanos, int dateSec, Category category, boolean refund) {
            this.amount = amount(stars, nanos);
            this.dateSec = dateSec;
            this.category = category == null ? Category.OTHER : category;
            this.refund = refund;
        }

        public boolean isExpense(Category filter) {
            return amount.signum() < 0 && category == filter;
        }
    }

    /** No implicit truncation: show another batch button after the automatic requests. */
    static final class Pages {
        static final int BATCH_SIZE = 6;
        private final Set<String> visited = new HashSet<>();
        private final Set<String> transactions = new HashSet<>();
        private String offset = "";
        private int batchSize;
        private boolean repeated;

        String offset() { return offset; }
        boolean hasMore() { return offset != null; }
        boolean repeated() { return repeated; }
        void beginBatch() { batchSize = 0; }

        boolean include(String id, boolean refund) {
            // Telegram can use the original transaction id again for a refund.
            return id == null || id.isEmpty() || transactions.add((refund ? "r:" : "t:") + id);
        }

        /** Call only on success. A retry must issue the exact same opaque cursor. */
        boolean advance(boolean hasNext, String next) {
            if (!hasMore()) return false;
            visited.add(offset);
            batchSize++;
            boolean cursor = hasNext && next != null && !next.isEmpty();
            repeated = cursor && visited.contains(next);
            offset = cursor && !repeated ? next : null;
            return hasMore() && batchSize < BATCH_SIZE;
        }
    }

    public static final class Summary {
        public final BigDecimal spent, received, refunded;
        public final int transactionCount;
        public final Map<Category, BigDecimal> categoryTotals;
        public final Map<String, BigDecimal> spentByMonth;
        // Keep whole-star accessors for callers of the original statistics API.
        public final long totalSpent, totalReceived, totalRefunded;
        public final Map<Category, Long> spentByCategory;

        Summary(BigDecimal spent, BigDecimal received, BigDecimal refunded, int count,
                Map<Category, BigDecimal> categories, Map<String, BigDecimal> months) {
            this.spent = spent;
            this.received = received;
            this.refunded = refunded;
            transactionCount = count;
            categoryTotals = Collections.unmodifiableMap(categories);
            spentByMonth = Collections.unmodifiableMap(months);
            totalSpent = spent.longValue();
            totalReceived = received.longValue();
            totalRefunded = refunded.longValue();
            Map<Category, Long> whole = new EnumMap<>(Category.class);
            for (Map.Entry<Category, BigDecimal> entry : categories.entrySet()) {
                whole.put(entry.getKey(), entry.getValue().longValue());
            }
            spentByCategory = Collections.unmodifiableMap(whole);
        }

        public List<Map.Entry<Category, BigDecimal>> topCategories() {
            List<Map.Entry<Category, BigDecimal>> list = new ArrayList<>(categoryTotals.entrySet());
            Collections.sort(list, (a, b) -> b.getValue().compareTo(a.getValue()));
            return list;
        }
    }

    private NexogramStarsStatsMath() {}

    public static BigDecimal amount(long stars, int nanos) {
        return nanos == 0 ? BigDecimal.valueOf(stars) : BigDecimal.valueOf(stars).add(BigDecimal.valueOf(nanos, 9));
    }

    public static Category classify(boolean gift, boolean reaction, boolean subscription,
                                    boolean paidMessage, boolean premiumGift, boolean botOrService) {
        if (premiumGift) return Category.PREMIUM;
        if (gift) return Category.GIFT;
        if (reaction) return Category.REACTION;
        if (subscription) return Category.SUBSCRIPTION;
        if (paidMessage) return Category.PAID_MEDIA;
        if (botOrService) return Category.BOT_SERVICE;
        return Category.OTHER;
    }

    /** Keep sortable keys separate from localized display labels. */
    public static String monthKey(int unixSec) {
        Calendar cal = Calendar.getInstance();
        cal.setTimeInMillis(unixSec * 1000L);
        return String.format(Locale.US, "%04d-%02d", cal.get(Calendar.YEAR), cal.get(Calendar.MONTH) + 1);
    }

    public static String monthLabel(String key) {
        if (key == null || key.length() != 7 || key.charAt(4) != '-') return "";
        for (int i = 0; i < 7; i++) {
            if (i != 4 && (key.charAt(i) < '0' || key.charAt(i) > '9')) return "";
        }
        int month = Integer.parseInt(key.substring(5));
        return month < 1 || month > 12 ? "" : MONTHS[month - 1] + " " + key.substring(0, 4);
    }

    public static float fraction(BigDecimal amount, BigDecimal maximum) {
        if (amount.signum() <= 0 || maximum.signum() <= 0) return 0;
        if (amount.compareTo(maximum) >= 0) return 1f;
        return (float) (amount.doubleValue() / maximum.doubleValue());
    }

    public static Summary aggregate(List<Entry> entries) {
        BigDecimal spent = BigDecimal.ZERO, received = BigDecimal.ZERO, refunded = BigDecimal.ZERO;
        int count = 0;
        Map<Category, BigDecimal> categories = new EnumMap<>(Category.class);
        Map<String, BigDecimal> months = new TreeMap<>(Collections.reverseOrder());
        if (entries != null) {
            for (Entry entry : entries) {
                if (entry == null) continue;
                count++;
                if (entry.amount.signum() > 0) {
                    if (entry.refund) refunded = refunded.add(entry.amount);
                    else received = received.add(entry.amount);
                } else if (entry.amount.signum() < 0) {
                    BigDecimal debit = entry.amount.negate();
                    spent = spent.add(debit);
                    categories.merge(entry.category, debit, BigDecimal::add);
                    months.merge(monthKey(entry.dateSec), debit, BigDecimal::add);
                }
            }
        }
        return new Summary(spent, received, refunded, count, categories, months);
    }
}
