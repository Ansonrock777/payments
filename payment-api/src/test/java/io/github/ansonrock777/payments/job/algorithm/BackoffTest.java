package io.github.ansonrock777.payments.job.algorithm;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.github.ansonrock777.payments.support.PropertyCheck;
import java.time.Duration;
import java.util.HashSet;
import java.util.Set;
import java.util.random.RandomGenerator;
import org.junit.jupiter.api.Test;

class BackoffTest {

    private final Backoff backoff = new Backoff(Duration.ofSeconds(1), Duration.ofSeconds(60));

    @Test
    void theWaitDoublesUntilTheCap() {
        RandomGenerator noJitter = () -> 0;
        assertThat(java.util.stream.IntStream.rangeClosed(1, 9)
                        .mapToLong(n -> backoff.delay(n, noJitter).toSeconds()))
                .containsExactly(1L, 2L, 4L, 8L, 16L, 32L, 60L, 60L, 60L);
    }

    @Test
    void theExtraIsNeverMoreThanAQuarterAndHugeCountsDoNotOverflow() {
        PropertyCheck.forAll("jitter", r -> new long[] {r.nextLong(), r.nextInt(1, Integer.MAX_VALUE)}, in -> {
            Duration wait = backoff.delay((int) in[1], PropertyCheck.random(in[0]));
            assertThat(wait).isBetween(Duration.ofSeconds(1), Duration.ofSeconds(75));
        });
    }

    /** E25: a hundred jobs that failed together must not come back together. */
    @Test
    void jobsThatFailTogetherComeBackSpreadOut() {
        RandomGenerator random = PropertyCheck.random(1);
        Set<Duration> waits = new HashSet<>();
        for (int i = 0; i < 100; i++) {
            waits.add(backoff.delay(7, random));
        }
        assertThat(waits).hasSizeGreaterThan(90);
    }

    @Test
    void zeroFailuresIsAMistake() {
        assertThatThrownBy(() -> backoff.delay(0, PropertyCheck.random(1)))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
