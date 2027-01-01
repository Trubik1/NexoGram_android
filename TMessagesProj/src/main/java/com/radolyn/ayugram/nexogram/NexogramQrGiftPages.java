package com.radolyn.ayugram.nexogram;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;

/** One request at a time. Market offsets are valid only for the exact set of collection ids. */
public final class NexogramQrGiftPages {
    private static final class Batch {
        final List<Long> ids;
        final NexogramQrGiftQuery.Pages offsets = new NexogramQrGiftQuery.Pages();

        Batch(List<Long> ids) {
            this.ids = Collections.unmodifiableList(new ArrayList<>(ids));
        }
    }

    private final ArrayDeque<Batch> batches = new ArrayDeque<>();

    public NexogramQrGiftPages(List<Long> ids, int serverLimit) {
        int perPage = Math.max(1, Math.min(5, serverLimit));
        LinkedHashSet<Long> distinct = new LinkedHashSet<>(ids);
        distinct.remove(null);
        distinct.remove(0L);
        List<Long> ordered = new ArrayList<>(distinct);
        for (int i = 0; i < ordered.size(); i += perPage) {
            batches.addLast(new Batch(ordered.subList(i, Math.min(i + perPage, ordered.size()))));
        }
    }

    public boolean hasMore() { return !batches.isEmpty(); }
    public List<Long> ids() { return hasMore() ? batches.getFirst().ids : Collections.emptyList(); }
    public String offset() { return hasMore() ? batches.getFirst().offsets.next() : null; }

    /** Rotate through different collections before fetching a second page of the same ones. */
    public void advance(String next) {
        Batch page = batches.pollFirst();
        if (page != null && page.offsets.advance(next)) batches.addLast(page);
    }

    /** An older Telegram layer or a lower server limit can reject merged requests. */
    public boolean useSingleCollections() {
        if (ids().size() < 2) return false;
        int pending = batches.size();
        for (int i = 0; i < pending; i++) {
            Batch batch = batches.removeFirst();
            if (batch.ids.size() == 1) {
                batches.addLast(batch);
            } else {
                for (Long id : batch.ids) batches.addLast(new Batch(Collections.singletonList(id)));
            }
        }
        return true;
    }
}
