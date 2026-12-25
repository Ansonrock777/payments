package io.github.ansonrock777.payments.job.algorithm;

import java.time.Duration;
import java.util.random.RandomGenerator;

/**
 * How long to wait before the next try: 1, 2, 4, 8 ... seconds, never more than the cap, plus up to a
 * quarter extra by chance (jitter).
 *
 * <p>Doubling gives a broken server time to get up. Without the jitter, everybody who failed at the same
 * moment would also come back at the same moment and knock it over again.
 */
public record Backoff(Duration first, Duration cap) {

    public Backoff {
        if (first.toMillis() < 1 || cap.compareTo(first) < 0) {
            throw new IllegalArgumentException("need 0 < first <= cap");
        }
    }

    /** @param failures how many tries have failed so far, at least 1 */
    public Duration delay(int failures, RandomGenerator random) {
        if (failures < 1) {
            throw new IllegalArgumentException("failures must be at least 1, was " + failures);
        }
        long wait = first.toMillis();
        // Stops at the cap, so a job that has failed 1,000 times cannot overflow the number.
        for (int i = 1; i < failures && wait < cap.toMillis(); i++) {
            wait *= 2;
        }
        wait = Math.min(wait, cap.toMillis());
        return Duration.ofMillis(wait + random.nextLong(wait / 4 + 1));
    }
}
