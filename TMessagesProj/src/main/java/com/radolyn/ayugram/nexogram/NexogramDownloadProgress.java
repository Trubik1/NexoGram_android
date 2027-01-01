package com.radolyn.ayugram.nexogram;

import java.util.IdentityHashMap;
import java.util.Map;
import java.util.function.Predicate;

/** Progress for the visible pill only. FileLoader owns operation lifetimes and cancellation. */
public final class NexogramDownloadProgress<T> {
    public static final long IDLE_MS = 20_000L;
    private static final long MIN_BYTES = 256 * 1024L;

    public static final class Snapshot {
        public final int count;
        public final long loaded, total, refreshInMs, generation;

        public boolean visibleAfter(long dismissedGeneration) {
            return count > 0 && generation > dismissedGeneration;
        }

        private Snapshot(int count, long loaded, long total, long refreshInMs, long generation) {
            this.generation = generation;
            this.count = count;
            this.loaded = loaded;
            this.total = total;
            this.refreshInMs = refreshInMs;
        }
    }

    private static final class Transfer {
        long loaded, total, changedAt, generation;
    }

    private long generation;

    // Identity matters when a cancelled file is retried under the same name.
    private final IdentityHashMap<T, Transfer> transfers = new IdentityHashMap<>();

    public synchronized void update(T operation, long loaded, long total, long now) {
        if (total < MIN_BYTES || loaded <= 0 || loaded >= total) {
            transfers.remove(operation);
            return;
        }
        Transfer entry = transfers.get(operation);
        if (entry == null) {
            entry = new Transfer();
            entry.generation = ++generation;
            transfers.put(operation, entry);
        }
        if (entry.loaded != loaded) entry.changedAt = now;
        entry.loaded = loaded;
        entry.total = total;
    }

    public synchronized void finish(T operation) {
        transfers.remove(operation);
    }

    public synchronized Snapshot snapshot(long now, Predicate<T> active) {
        int count = 0;
        long loaded = 0, total = 0, refresh = IDLE_MS, latest = 0;
        for (Map.Entry<T, Transfer> item : transfers.entrySet()) {
            Transfer entry = item.getValue();
            long age = now - entry.changedAt;
            if (age >= IDLE_MS || !active.test(item.getKey())) continue;
            count++;
            latest = Math.max(latest, entry.generation);
            loaded += entry.loaded;
            total += entry.total;
            refresh = Math.min(refresh, IDLE_MS - Math.max(0, age));
        }
        return new Snapshot(count, loaded, total, count == 0 ? 0 : refresh, latest);
    }
}
