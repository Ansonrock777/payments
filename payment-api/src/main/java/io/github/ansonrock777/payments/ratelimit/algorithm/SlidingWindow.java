package io.github.ansonrock777.payments.ratelimit.algorithm;

import java.util.ArrayDeque;
import java.util.function.LongSupplier;

/**
 * At most {@code limit} requests in any {@code window}. Remembers the time of every request it let through, in
 * a queue: oldest at the front. Exact, but needs memory for {@code limit} times per shop.
 *
 * <p>One call may drop many old times, but every time is added once and dropped once: O(1) on average.
 *
 * <p>Not used by the API. It is here to compare with {@link TokenBucket}, see ADR-0005.
 */
public final class SlidingWindow implements RateLimiter {

    private final int limit;
    private final long window;
    private final LongSupplier nanos;
    private final ArrayDeque<Long> times = new ArrayDeque<>();

    public SlidingWindow(int limit, long windowNanos, LongSupplier nanos) {
        if (limit < 1 || windowNanos < 1) {
            throw new IllegalArgumentException("limit and window must be at least 1");
        }
        this.limit = limit;
        this.window = windowNanos;
        this.nanos = nanos;
    }

    @Override
    public synchronized long tryTake() {
        long now = nanos.getAsLong();
        while (!times.isEmpty() && now - times.peekFirst() >= window) {
            times.pollFirst();
        }
        if (times.size() == limit) {
            return Math.min(window, window - (now - times.peekFirst())); // never more than one window (clock set back)
        }
        times.addLast(now);
        return 0;
    }
}
