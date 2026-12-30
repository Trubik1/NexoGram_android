package com.radolyn.ayugram.nexogram;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.ToIntFunction;

/** Boundaries for the read-only chat overlay. The Telegram cache and its paging anchors stay authoritative. */
public final class NexogramHistory {
    private NexogramHistory() {}

    public static boolean keep(boolean enabled, int message, long dialog, boolean scheduled,
                               boolean encrypted, boolean service, int ttl, int mediaTtl) {
        return enabled && message > 0 && dialog != 0 && !scheduled && !encrypted && !service
                && ttl == 0 && mediaTtl == 0;
    }

    static String enrich(String current, String incoming) {
        if (current != null && !current.isEmpty()) return current;
        return incoming == null ? "" : incoming;
    }

    static boolean changed(String oldText, String newText) {
        return !enrich(oldText, "").equals(enrich(newText, ""));
    }

    static String searchable(String value) {
        if (value == null) return "";
        return java.text.Normalizer.normalize(value, java.text.Normalizer.Form.NFKC)
                .toLowerCase(java.util.Locale.ROOT).replace('ё', 'е');
    }

    static String source(String server, boolean deletes, boolean edits) {
        // A newly enabled category must also download older records. Never include the bearer token.
        while (server.endsWith("/")) server = server.substring(0, server.length() - 1);
        return server + (deletes ? "#d" : "#") + (edits ? "e" : "");
    }

    static boolean canJump(long account, long source, long dialog, int mid, boolean deleted, boolean keepDeleted) {
        return account > 0 && source == account && dialog != 0 && dialog != Long.MIN_VALUE
                && mid > 0 && (!deleted || keepDeleted);
    }

    /** A Telegram page around an absent id may end just before the desired archived row. */
    static <T> Window missingTarget(List<T> copies, ToIntFunction<T> id, int type, int anchor) {
        if (type != 3 || anchor <= 0) return null;
        for (T row : copies) if (id.applyAsInt(row) == anchor) return null;
        return new Window(anchor, anchor);
    }

    public static final class Window {
        public final int first, last;
        private Window(int first, int last) {
            this.first = first;
            this.last = last;
        }
    }

    /** Types match MessagesController.LOAD_*. End means an authoritative (non-cache) history boundary. */
    public static <T> Window window(List<T> live, ToIntFunction<T> id, int type,
                                    int anchor, int newest, boolean end) {
        int lo = Integer.MAX_VALUE, hi = 0;
        for (T row : live) {
            int value = id.applyAsInt(row);
            if (value > 0) {
                lo = Math.min(lo, value);
                hi = Math.max(hi, value);
            }
        }
        if (hi == 0 && (!end || type > 2)) return null;
        switch (type) {
            case 0:
                if (end) lo = 1;
                hi = anchor > 0 ? anchor - 1 : Integer.MAX_VALUE;
                break;
            case 1:
                if (anchor == Integer.MAX_VALUE) return null;
                if (anchor > 0) lo = anchor + 1;
                if (end) hi = Integer.MAX_VALUE;
                break;
            case 2:
                if (end) lo = 1;
                if (newest <= hi || hi == 0) hi = Integer.MAX_VALUE;
                break;
            case 3: case 4:
                break;
            default:
                return null;
        }
        return hi < lo ? null : new Window(lo, hi);
    }

    /** Preserve pending messages and Telegram's own sort order. Never insert an id twice. */
    public static <T> ArrayList<T> merge(List<T> live, List<T> archive, ToIntFunction<T> id,
                                         boolean ascending, Consumer<T> markCached) {
        Map<Integer, T> cached = new HashMap<>();
        for (T item : live) cached.put(id.applyAsInt(item), item);
        Set<Integer> seen = new HashSet<>();
        ArrayList<T> pending = new ArrayList<>();
        for (T item : archive) {
            int key = id.applyAsInt(item);
            if (key <= 0 || !seen.add(key)) continue;
            T existing = cached.get(key);
            if (existing != null) markCached.accept(existing);
            else pending.add(item);
        }
        pending.sort((a, b) -> ascending ? Integer.compare(id.applyAsInt(a), id.applyAsInt(b))
                : Integer.compare(id.applyAsInt(b), id.applyAsInt(a)));
        ArrayList<T> result = new ArrayList<>(live.size() + pending.size());
        int offset = 0;
        for (T item : live) {
            int key = id.applyAsInt(item);
            if (key > 0) {
                while (offset < pending.size()) {
                    int next = id.applyAsInt(pending.get(offset));
                    if (ascending ? next >= key : next <= key) break;
                    result.add(pending.get(offset++));
                }
            }
            result.add(item);
        }
        while (offset < pending.size()) result.add(pending.get(offset++));
        return result;
    }
}
