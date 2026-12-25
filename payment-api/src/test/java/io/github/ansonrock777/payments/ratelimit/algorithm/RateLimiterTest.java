package io.github.ansonrock777.payments.ratelimit.algorithm;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.github.ansonrock777.payments.support.PropertyCheck;
import io.github.ansonrock777.payments.support.Race;
import java.math.BigInteger;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicLong;
import org.junit.jupiter.api.Test;

class RateLimiterTest {

    private static final long SECOND = 1_000_000_000L;

    private final AtomicLong now = new AtomicLong(5 * SECOND);

    private static int allowed(RateLimiter limiter, int requests) {
        int n = 0;
        for (int i = 0; i < requests; i++) {
            n += limiter.tryTake() == 0 ? 1 : 0;
        }
        return n;
    }

    @Test
    void aBurstIsAllowedAndThenTheSteadyRate() {
        var bucket = new TokenBucket(3, 2, now::get);
        assertThat(allowed(bucket, 10)).isEqualTo(3);
        assertThat(bucket.tryTake()).isEqualTo(SECOND / 2); // 2 a second: the next one in half a second
        now.addAndGet(SECOND / 2 - 1);
        assertThat(bucket.tryTake()).isEqualTo(1);
        now.addAndGet(1);
        assertThat(bucket.tryTake()).isZero();
        now.addAndGet(60 * SECOND);
        assertThat(allowed(bucket, 10)).as("never more than the bucket holds").isEqualTo(3);
    }

    /** E34 */
    @Test
    void aYearOfSilenceDoesNotOverflow() {
        var bucket = new TokenBucket(1_000, 1_000, now::get);
        allowed(bucket, 1_000);
        now.addAndGet(Duration.ofDays(365).toNanos());
        assertThat(allowed(bucket, 5_000)).isEqualTo(1_000);
    }

    /** E34 */
    @Test
    void aClockThatIsSetBackNeitherTakesTokensNorBlocksTheShop() {
        var bucket = new TokenBucket(2, 1, now::get);
        bucket.tryTake();
        now.addAndGet(-3 * SECOND);
        assertThat(allowed(bucket, 5)).isEqualTo(1);
        now.addAndGet(SECOND);
        assertThat(allowed(bucket, 5)).as("filling goes on from the new time").isEqualTo(1);

        var window = new SlidingWindow(1, SECOND, now::get);
        window.tryTake();
        now.addAndGet(-3 * SECOND);
        assertThat(window.tryTake()).isEqualTo(SECOND);
    }

    record Traffic(int burst, int perSecond, long[] pauses) {}

    /** The trusted version keeps every number exact and never has to think about overflow. */
    @Test
    void theBucketMatchesASimpleExactOne() {
        PropertyCheck.forAll(
                "token bucket",
                r -> new Traffic(
                        r.nextInt(1, 20),
                        r.nextInt(1, 1_000),
                        r.longs(
                                        200,
                                        0,
                                        r.nextBoolean()
                                                ? SECOND / 100
                                                : Duration.ofDays(180).toNanos())
                                .toArray()),
                t -> {
                    now.set(0);
                    var bucket = new TokenBucket(t.burst(), t.perSecond(), now::get);
                    BigInteger token = BigInteger.valueOf(SECOND);
                    BigInteger full = token.multiply(BigInteger.valueOf(t.burst()));
                    BigInteger level = full;
                    for (long pause : t.pauses()) {
                        now.addAndGet(pause);
                        level = level.add(BigInteger.valueOf(pause).multiply(BigInteger.valueOf(t.perSecond())))
                                .min(full);
                        boolean expected = level.compareTo(token) >= 0;
                        if (expected) {
                            level = level.subtract(token);
                        }
                        assertThat(bucket.tryTake() == 0).isEqualTo(expected);
                    }
                });
    }

    @Test
    void theWindowMatchesCountingAllOldRequests() {
        PropertyCheck.forAll(
                "sliding window",
                r -> new Traffic(
                        r.nextInt(1, 10), 1, r.longs(200, 0, SECOND / 3).toArray()),
                t -> {
                    now.set(0);
                    var window = new SlidingWindow(t.burst(), SECOND, now::get);
                    List<Long> accepted = new ArrayList<>();
                    for (long pause : t.pauses()) {
                        long time = now.addAndGet(pause);
                        boolean expected =
                                accepted.stream().filter(a -> a > time - SECOND).count() < t.burst();
                        assertThat(window.tryTake() == 0).isEqualTo(expected);
                        if (expected) {
                            accepted.add(time);
                        }
                    }
                });
    }

    /** Waiting exactly as long as we were told must be enough. */
    @Test
    void theWaitIsNeverTooShort() {
        PropertyCheck.forAll(
                "wait",
                r -> new Traffic(
                        r.nextInt(1, 5),
                        r.nextInt(1, 1_000),
                        r.longs(50, 0, SECOND / 50).toArray()),
                t -> {
                    now.set(0);
                    for (RateLimiter limiter : List.of(
                            new TokenBucket(t.burst(), t.perSecond(), now::get),
                            new SlidingWindow(t.burst(), SECOND, now::get))) {
                        for (long pause : t.pauses()) {
                            now.addAndGet(pause);
                            long wait = limiter.tryTake();
                            if (wait > 0) {
                                now.addAndGet(wait);
                                assertThat(limiter.tryTake()).isZero();
                            }
                        }
                    }
                });
    }

    @Test
    void manyThreadsGetExactlyTheBurst() {
        for (RateLimiter limiter :
                List.of(new TokenBucket(1_000, 1, now::get), new SlidingWindow(1_000, SECOND, now::get))) {
            var outcomes = Race.run(8, i -> allowed(limiter, 500));
            assertThat(outcomes.stream().mapToInt(Race.Outcome::value).sum()).isEqualTo(1_000);
        }
    }

    @Test
    void nonsenseSettingsAreRefused() {
        assertThatThrownBy(() -> new TokenBucket(0, 1, now::get)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new TokenBucket(1, 0, now::get)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new SlidingWindow(0, 1, now::get)).isInstanceOf(IllegalArgumentException.class);
    }
}
