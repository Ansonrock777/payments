package io.github.ansonrock777.payments.job;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

/** The scheduler alone, with a list instead of the table. SchedulerIT runs it with everything else. */
class JobSchedulerTest {

    private static final Duration LONG = Duration.ofHours(1);

    private final List<DueJob> table = new CopyOnWriteArrayList<>();
    private final AtomicInteger loads = new AtomicInteger();
    private final BlockingQueue<Long> ran = new LinkedBlockingQueue<>();
    private JobScheduler scheduler;

    private void start(int workers, Duration reloadEvery, java.util.function.LongConsumer run) {
        scheduler = new JobScheduler(
                (until, limit) -> {
                    loads.incrementAndGet();
                    return table.stream()
                            .filter(j -> !j.at().isAfter(until))
                            .sorted(DueJob.ORDER)
                            .limit(limit)
                            .toList();
                },
                run,
                Clock.systemUTC(),
                workers,
                reloadEvery,
                true);
        scheduler.start();
    }

    private void waitForFirstLoad() throws InterruptedException {
        for (int i = 0; i < 500 && loads.get() == 0; i++) {
            Thread.sleep(10);
        }
        Thread.sleep(50); // and let it fall asleep
    }

    @AfterEach
    void stop() {
        if (scheduler.isRunning()) {
            scheduler.stop();
        }
    }

    /** E35 */
    @Test
    void runsByTimeAndOnTheSameInstantByNumber() throws Exception {
        Instant past = Instant.now().minusSeconds(60);
        table.addAll(List.of(
                new DueJob(past, 9), new DueJob(past, 3), new DueJob(past.minusSeconds(1), 7), new DueJob(past, 5)));
        start(1, LONG, ran::add);
        List<Long> order = new ArrayList<>();
        for (int i = 0; i < 4; i++) {
            order.add(ran.poll(5, TimeUnit.SECONDS));
        }
        assertThat(order).containsExactly(7L, 3L, 5L, 9L);
    }

    @Test
    void aSoonerJobWakesItUpEarly() throws Exception {
        table.add(new DueJob(Instant.now().plusSeconds(600), 1));
        start(2, LONG, ran::add);
        waitForFirstLoad();
        scheduler.wakeUpFor(new DueJob(Instant.now(), 2));
        assertThat(ran.poll(2, TimeUnit.SECONDS)).isEqualTo(2);
        assertThat(ran.poll(200, TimeUnit.MILLISECONDS)).as("job 1 is not due").isNull();
        assertThat(loads).as("it did not look at the table again").hasValue(1);
    }

    @Test
    void neverRunsAJobTooEarly() throws Exception {
        Instant due = Instant.now().plusMillis(700);
        table.add(new DueJob(due, 1));
        start(1, LONG, ran::add);
        assertThat(ran.poll(5, TimeUnit.SECONDS)).isEqualTo(1);
        assertThat(Instant.now()).isAfterOrEqualTo(due);
    }

    @Test
    void theNextLoadFindsWhatNobodyToldUs() throws Exception {
        start(1, Duration.ofMillis(200), ran::add);
        waitForFirstLoad();
        table.add(new DueJob(Instant.now(), 1)); // for example from another copy of the app
        assertThat(ran.poll(5, TimeUnit.SECONDS)).isEqualTo(1);
    }

    /** More due jobs than fit in one load. */
    @Test
    void aBigBacklogIsWorkedOffWithoutWaitingForTheNextLoad() throws Exception {
        Instant past = Instant.now().minusSeconds(60);
        for (long id = 1; id <= 2_500; id++) {
            table.add(new DueJob(past, id));
        }
        CountDownLatch all = new CountDownLatch(2_500);
        start(4, LONG, id -> {
            if (table.remove(new DueJob(past, id))) {
                all.countDown();
            }
        });
        assertThat(all.await(20, TimeUnit.SECONDS)).isTrue();
    }

    @Test
    void anErrorInOneJobOrInTheTableDoesNotStopIt() throws Exception {
        table.add(new DueJob(Instant.now(), 1));
        AtomicInteger calls = new AtomicInteger();
        scheduler = new JobScheduler(
                (until, limit) -> {
                    if (calls.incrementAndGet() == 1) {
                        throw new IllegalStateException("the database is restarting");
                    }
                    return List.copyOf(table);
                },
                id -> {
                    ran.add(id);
                    throw new IllegalStateException("broken job");
                },
                Clock.systemUTC(),
                1,
                LONG,
                true);
        scheduler.start();
        assertThat(ran.poll(5, TimeUnit.SECONDS)).isEqualTo(1);
        waitForFirstLoad();
        scheduler.wakeUpFor(new DueJob(Instant.now(), 2));
        assertThat(ran.poll(5, TimeUnit.SECONDS)).isEqualTo(2);
    }

    @Test
    void stopWaitsForTheRunningJob() throws Exception {
        table.add(new DueJob(Instant.now(), 1));
        CountDownLatch started = new CountDownLatch(1);
        start(1, LONG, id -> {
            started.countDown();
            try {
                Thread.sleep(300);
            } catch (InterruptedException e) {
                return;
            }
            ran.add(id);
        });
        assertThat(started.await(5, TimeUnit.SECONDS)).isTrue();
        scheduler.stop();
        assertThat(ran).containsExactly(1L);
        assertThat(scheduler.isRunning()).isFalse();
    }
}
