package cc.social.core;

import java.util.ArrayDeque;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.LongSupplier;

/** Sliding-window limiter keyed by string. Bounded: the oldest keys are dropped past {@code maxKeys}. Thread-safe. */
public final class RateLimiter {
    private final LongSupplier clock;
    private final int maxKeys;
    private final Map<String, ArrayDeque<Long>> hits;

    public RateLimiter(LongSupplier clock, int maxKeys) {
        this.clock = clock;
        this.maxKeys = maxKeys;
        this.hits = new LinkedHashMap<>(64, 0.75f, true) {
            @Override
            protected boolean removeEldestEntry(Map.Entry<String, ArrayDeque<Long>> eldest) {
                return size() > RateLimiter.this.maxKeys;
            }
        };
    }

    /** True and records a hit when fewer than {@code max} hits happened in the last {@code windowMillis}. */
    public synchronized boolean tryAcquire(String key, int max, long windowMillis) {
        long now = clock.getAsLong();
        ArrayDeque<Long> q = hits.computeIfAbsent(key, k -> new ArrayDeque<>());
        while (!q.isEmpty() && now - q.peekFirst() >= windowMillis) {
            q.pollFirst();
        }
        if (q.size() >= max) {
            return false;
        }
        q.addLast(now);
        return true;
    }

    public synchronized int size() {
        return hits.size();
    }

    public synchronized void clear() {
        hits.clear();
    }
}
