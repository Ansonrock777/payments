package io.github.ansonrock777.payments.ratelimit.algorithm;

import java.util.function.LongSupplier;

/**
 * A bucket holds up to {@code burst} tokens and gets {@code perSecond} new ones every second. A request takes
 * one token; an empty bucket means wait. O(1) time, and two numbers of memory.
 *
 * <p>Nobody fills the bucket in the background. On each request we work out what has been added since the last
 * one. We count in billionths of a token, so one nanosecond adds exactly {@code perSecond} of them and nothing
 * is ever lost by rounding.
 */
public final class TokenBucket implements RateLimiter {

    private static final long TOKEN = 1_000_000_000L;

    private final long perSecond;
    private final long full;
    private final LongSupplier nanos;
    private long level;
    private long last;

    /** @param nanos the clock. A test can pass one that it moves by hand */
    public TokenBucket(int burst, int perSecond, LongSupplier nanos) {
        if (burst < 1 || perSecond < 1) {
            throw new IllegalArgumentException("burst and perSecond must be at least 1");
        }
        this.perSecond = perSecond;
        this.full = burst * TOKEN;
        this.nanos = nanos;
        this.level = full;
        this.last = nanos.getAsLong();
    }

    @Override
    public synchronized long tryTake() {
        long now = nanos.getAsLong(); // read inside the lock, so no thread brings an older time than the last one
        long passed = Math.max(0, now - last); // a clock that was set back adds nothing, and takes nothing away
        last = now;
        // Compare before multiplying: a year in nanoseconds times perSecond does not fit in a long.
        long untilFull = Math.ceilDiv(full - level, perSecond);
        level = passed >= untilFull ? full : level + passed * perSecond;
        if (level < TOKEN) {
            return Math.ceilDiv(TOKEN - level, perSecond);
        }
        level -= TOKEN;
        return 0;
    }
}
