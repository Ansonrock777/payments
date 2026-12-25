package io.github.ansonrock777.payments.ratelimit;

import io.github.ansonrock777.payments.ratelimit.algorithm.RateLimiter;
import io.github.ansonrock777.payments.ratelimit.algorithm.TokenBucket;
import java.time.Clock;
import java.time.Instant;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/** One bucket per shop, so a shop that floods us only empties its own. */
// shortcut: each copy of the app counts for itself, move the buckets to a shared store if there are ever many copies
@Component
public class ShopLimits {

    // Shops are created by staff only, so this map cannot be made to grow from outside.
    private final Map<Long, RateLimiter> buckets = new ConcurrentHashMap<>();
    private final Clock clock;
    private final int burst;
    private final int perSecond;

    ShopLimits(
            Clock clock,
            @Value("${payments.rate-limit.burst}") int burst,
            @Value("${payments.rate-limit.per-second}") int perSecond) {
        this.clock = clock;
        this.burst = burst;
        this.perSecond = perSecond;
        newBucket(); // wrong settings stop the start, not the first request
    }

    /** @return 0 if the request may go on, otherwise the whole seconds to wait */
    public long tryTake(long merchantId) {
        return Math.ceilDiv(
                buckets.computeIfAbsent(merchantId, id -> newBucket()).tryTake(), 1_000_000_000L);
    }

    private RateLimiter newBucket() {
        return new TokenBucket(burst, perSecond, () -> {
            Instant now = clock.instant();
            return now.getEpochSecond() * 1_000_000_000L + now.getNano();
        });
    }
}
