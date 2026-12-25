package io.github.ansonrock777.payments.ratelimit;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.ansonrock777.payments.ratelimit.algorithm.RateLimiter;
import io.github.ansonrock777.payments.ratelimit.algorithm.SlidingWindow;
import io.github.ansonrock777.payments.ratelimit.algorithm.TokenBucket;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.openjdk.jmh.annotations.Benchmark;
import org.openjdk.jmh.annotations.BenchmarkMode;
import org.openjdk.jmh.annotations.Fork;
import org.openjdk.jmh.annotations.Measurement;
import org.openjdk.jmh.annotations.Mode;
import org.openjdk.jmh.annotations.OutputTimeUnit;
import org.openjdk.jmh.annotations.Param;
import org.openjdk.jmh.annotations.Scope;
import org.openjdk.jmh.annotations.Setup;
import org.openjdk.jmh.annotations.State;
import org.openjdk.jmh.annotations.Threads;
import org.openjdk.jmh.annotations.Warmup;
import org.openjdk.jmh.profile.GCProfiler;
import org.openjdk.jmh.runner.Runner;
import org.openjdk.jmh.runner.options.OptionsBuilder;

/**
 * How long one decision takes. Run it with {@code .\mvnw.cmd test -Pbench -pl payment-api}, and close other
 * programs first. The numbers are in ADR-0005.
 */
@State(Scope.Benchmark)
@BenchmarkMode(Mode.AverageTime)
@OutputTimeUnit(TimeUnit.NANOSECONDS)
@Warmup(iterations = 3, time = 1)
@Measurement(iterations = 5, time = 1)
@Fork(2)
public class LimiterBenchmark {

    @Param({"bucket", "window"})
    public String kind;

    /** 100 a second is a busy shop that is mostly refused; a billion a second is never refused. */
    @Param({"100", "1000000000"})
    public int perSecond;

    private RateLimiter limiter;

    @Setup
    public void setup() {
        limiter = kind.equals("bucket")
                ? new TokenBucket(perSecond, perSecond, System::nanoTime)
                // One second would need memory for a billion times. A thousandth has the same rate.
                : perSecond > 1_000
                        ? new SlidingWindow(perSecond / 1_000, 1_000_000L, System::nanoTime)
                        : new SlidingWindow(perSecond, 1_000_000_000L, System::nanoTime);
    }

    @Benchmark
    @Threads(1)
    public long oneThread() {
        return limiter.tryTake();
    }

    @Benchmark
    @Threads(8)
    public long eightThreads() {
        return limiter.tryTake();
    }

    @Test
    @Tag("bench")
    void run() throws Exception {
        var results = new Runner(new OptionsBuilder()
                        .include(LimiterBenchmark.class.getName())
                        .addProfiler(GCProfiler.class)
                        .build())
                .run();
        assertThat(results).hasSize(8);
    }
}
