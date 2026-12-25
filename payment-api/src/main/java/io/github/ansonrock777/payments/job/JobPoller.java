package io.github.ansonrock777.payments.job;

import jakarta.annotation.PreDestroy;
import java.time.Clock;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

// shortcut: asks the table every second and waits for the slowest job of a round; the scheduler of M6.2 replaces it
@Component
class JobPoller {

    private final JobRepository jobs;
    private final JobWorker worker;
    private final Clock clock;
    private final ExecutorService threads;

    JobPoller(JobRepository jobs, JobWorker worker, Clock clock, @Value("${payments.jobs.workers}") int workers) {
        this.jobs = jobs;
        this.worker = worker;
        this.clock = clock;
        this.threads = Executors.newFixedThreadPool(workers);
    }

    @Scheduled(initialDelayString = "${payments.jobs.poll-every}", fixedDelayString = "${payments.jobs.poll-every}")
    void poll() throws InterruptedException {
        List<Long> due = jobs.findDue(clock.instant(), 100);
        threads.invokeAll(
                due.stream().map(id -> (Callable<Boolean>) () -> worker.run(id)).toList());
    }

    @PreDestroy
    void stop() {
        threads.shutdown();
    }
}
