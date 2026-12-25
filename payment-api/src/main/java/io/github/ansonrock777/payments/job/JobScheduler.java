package io.github.ansonrock777.payments.job;

import io.github.ansonrock777.payments.job.algorithm.MinHeap;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Semaphore;
import java.util.concurrent.TimeUnit;
import java.util.function.BiFunction;
import java.util.function.LongConsumer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.SmartLifecycle;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionalEventListener;

/**
 * Starts every job at its time. The next jobs are in a heap, and one thread sleeps until the first one is due.
 * A sooner job wakes it up early.
 *
 * <p>The heap is only a reminder. The table is the truth: it is read again every {@code reload-every}, which
 * finds jobs of a worker that died or of another copy of the app, and at the start, which rebuilds the heap
 * after a restart. A reminder for a job that is done, cancelled or taken does no harm, because claiming it fails.
 */
@Component
class JobScheduler implements SmartLifecycle {

    private static final Logger log = LoggerFactory.getLogger(JobScheduler.class);
    private static final int MAX_LOAD = 1_000;

    private final BiFunction<Instant, Integer, List<DueJob>> table;
    private final LongConsumer run;
    private final Clock clock;
    private final int workers;
    private final Duration reloadEvery;
    private final boolean automatic;

    private final MinHeap<DueJob> heap = new MinHeap<>(DueJob.ORDER); // guarded by this
    private Instant nextLoad = Instant.MIN; // guarded by this
    private Thread sleeper;
    private ExecutorService pool;

    @Autowired
    JobScheduler(
            JobRepository jobs,
            JobWorker worker,
            Clock clock,
            @Value("${payments.jobs.workers}") int workers,
            @Value("${payments.jobs.reload-every}") Duration reloadEvery,
            @Value("${payments.jobs.automatic}") boolean automatic) {
        this(jobs::findUpcoming, worker::run, clock, workers, reloadEvery, automatic);
    }

    /** @param table finds what can run until then, the earliest first, and at most so many */
    JobScheduler(
            BiFunction<Instant, Integer, List<DueJob>> table,
            LongConsumer run,
            Clock clock,
            int workers,
            Duration reloadEvery,
            boolean automatic) {
        this.table = table;
        this.run = run;
        this.clock = clock;
        this.workers = workers;
        this.reloadEvery = reloadEvery;
        this.automatic = automatic;
    }

    /** After the commit, never before: a worker must be able to see the row. */
    @TransactionalEventListener
    synchronized void wakeUpFor(DueJob job) {
        // Later ones stay in the table until the load that covers them, so the heap stays small.
        if (sleeper != null && job.at().isBefore(nextLoad)) {
            heap.add(job);
            notifyAll();
        }
    }

    private void loop() {
        Semaphore free = new Semaphore(workers);
        while (!Thread.currentThread().isInterrupted()) {
            try {
                DueJob next = waitForNext();
                if (next == null) {
                    load();
                    continue;
                }
                free.acquire(); // with all workers busy, the rest stays in the heap, in order
                pool.execute(() -> {
                    try {
                        run.accept(next.id());
                    } catch (RuntimeException e) {
                        log.error("Job {} could not be run now, the next load finds it again", next.id(), e);
                    } finally {
                        free.release();
                    }
                });
            } catch (InterruptedException e) {
                return; // stop() was called
            } catch (RuntimeException e) {
                log.error("The scheduler could not read the jobs table, trying again", e);
                synchronized (this) {
                    nextLoad = Instant.MIN;
                }
                try {
                    Thread.sleep(1_000);
                } catch (InterruptedException stop) {
                    return;
                }
            }
        }
    }

    /** @return the first job as soon as it is due, or null when it is time to read the table */
    private synchronized DueJob waitForNext() throws InterruptedException {
        while (true) {
            Instant now = clock.instant();
            if (!now.isBefore(nextLoad)) {
                return null;
            }
            DueJob first = heap.peek();
            if (first != null && !first.at().isAfter(now)) {
                return heap.poll();
            }
            Instant until = first != null && first.at().isBefore(nextLoad) ? first.at() : nextLoad;
            wait(Math.max(1, Duration.between(now, until).toMillis())); // or until somebody calls notifyAll
        }
    }

    private void load() {
        Instant now = clock.instant();
        Instant until = now.plus(reloadEvery);
        synchronized (this) {
            // Before reading the table: what is added while we read must not be thrown away.
            heap.clear();
            nextLoad = until;
        }
        List<DueJob> upcoming = table.apply(until, MAX_LOAD);
        synchronized (this) {
            upcoming.forEach(heap::add);
            if (upcoming.size() == MAX_LOAD) {
                nextLoad = upcoming.getLast().at().isAfter(now)
                        ? upcoming.getLast().at()
                        : now.plusSeconds(1);
            }
        }
    }

    @Override
    public boolean isAutoStartup() {
        return automatic;
    }

    @Override
    public synchronized void start() {
        pool = Executors.newFixedThreadPool(workers);
        nextLoad = Instant.MIN;
        sleeper = Thread.ofPlatform().name("job-scheduler").start(this::loop);
    }

    /** Lets running jobs finish. If one takes too long, its lease runs out and it is run again later. */
    @Override
    public void stop() {
        synchronized (this) {
            sleeper.interrupt();
            sleeper = null;
        }
        pool.shutdown();
        try {
            if (!pool.awaitTermination(10, TimeUnit.SECONDS)) {
                log.warn("Some jobs were still running at the stop");
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    @Override
    public synchronized boolean isRunning() {
        return sleeper != null;
    }
}
