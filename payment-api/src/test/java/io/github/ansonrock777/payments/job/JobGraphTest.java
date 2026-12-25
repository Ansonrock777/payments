package io.github.ansonrock777.payments.job;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.github.ansonrock777.payments.support.IntegrationTest;
import io.github.ansonrock777.payments.support.TestClock;
import java.time.Clock;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.support.TransactionTemplate;

@IntegrationTest
class JobGraphTest {

    @Autowired
    JobRepository jobs;

    @Autowired
    JobWorker worker;

    @Autowired
    TransactionTemplate tx;

    @Autowired
    JdbcClient jdbc;

    @Autowired
    TestClock clock;

    private final String prefix = UUID.randomUUID() + ":";

    private NewJob job(String name, String... after) {
        return new NewJob(
                JobType.RECONCILE,
                null,
                prefix + name,
                clock.instant(),
                "{}",
                List.of(after).stream().map(a -> prefix + a).toList());
    }

    private void save(NewJob... newJobs) {
        tx.executeWithoutResult(s -> jobs.addAll(List.of(newJobs)));
    }

    private Map<Long, String> stored() {
        return jdbc.sql("SELECT id, dedupe_key FROM jobs WHERE dedupe_key LIKE :p")
                .param("p", prefix + "%")
                .query(rs -> {
                    var map = new java.util.HashMap<Long, String>();
                    while (rs.next()) {
                        map.put(rs.getLong(1), rs.getString(2).substring(prefix.length()));
                    }
                    return map;
                });
    }

    private long id(String name) {
        return stored().entrySet().stream()
                .filter(e -> e.getValue().equals(name))
                .findFirst()
                .orElseThrow()
                .getKey();
    }

    /** d waits for b and c, and both wait for a. They are given in the wrong order on purpose. */
    @Test
    void T9_dependentJobsRunInTheRightOrder() {
        save(job("d", "b", "c"), job("c", "a"), job("b", "a"), job("a"));
        List<String> order = new ArrayList<>();
        while (order.size() < 4) {
            int before = order.size();
            stored().entrySet().stream()
                    .sorted(Map.Entry.<Long, String>comparingByKey().reversed()) // the newest first, to make it hard
                    .forEach(e -> jobs.claim(e.getKey(), clock.instant(), Duration.ofMinutes(1))
                            .ifPresent(claimed -> {
                                order.add(e.getValue());
                                jobs.finish(claimed, "DONE", null, clock.instant());
                            }));
            assertThat(order).as("somebody could run").hasSizeGreaterThan(before);
        }
        assertThat(order.getFirst()).isEqualTo("a");
        assertThat(order.getLast()).isEqualTo("d");
    }

    /** E37 */
    @Test
    void T9_aCircleIsRefusedAndNothingIsStored() {
        assertThatThrownBy(() -> save(job("x"), job("a", "b"), job("b", "a")))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("circle");
        assertThat(stored()).isEmpty();
    }

    @Test
    void waitingForAJobThatDoesNotExistIsRefused() {
        assertThatThrownBy(() -> save(job("a", "nobody"))).hasMessageContaining("nobody");
        assertThat(stored()).isEmpty();
    }

    @Test
    void aNewJobMayWaitForAStoredOne() {
        save(job("first"));
        save(job("second", "first"));
        assertThat(jobs.claim(id("second"), clock.instant(), Duration.ofMinutes(1)))
                .isEmpty();
        var first =
                jobs.claim(id("first"), clock.instant(), Duration.ofMinutes(1)).orElseThrow();
        jobs.finish(first, "DONE", null, clock.instant());
        assertThat(jobs.claim(id("second"), clock.instant(), Duration.ofMinutes(1)))
                .isPresent();
    }

    /** E36: the heap still has the job, the table says cancelled. */
    @Test
    void aJobThatIsCancelledWhileItWaitsInTheHeapDoesNotRun() throws Exception {
        save(job("a"));
        long id = id("a");
        var results = new LinkedBlockingQueue<Boolean>();
        var due = new DueJob(java.time.Instant.now().plusMillis(500), id);
        var scheduler = new JobScheduler(
                (until, limit) -> List.of(due),
                job -> results.add(worker.run(job)),
                Clock.systemUTC(),
                1,
                Duration.ofHours(1),
                true);
        scheduler.start();
        try {
            tx.executeWithoutResult(s -> jobs.cancel(prefix + "a", "not needed", clock.instant()));
            assertThat(results.poll(5, TimeUnit.SECONDS)).isFalse();
        } finally {
            scheduler.stop();
        }
        assertThat(jdbc.sql("SELECT status || attempts FROM jobs WHERE id = :id")
                        .param("id", id)
                        .query(String.class)
                        .single())
                .isEqualTo("CANCELLED0");
    }
}
