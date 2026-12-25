package io.github.ansonrock777.payments.job;

import io.github.ansonrock777.payments.common.CrashPoints;
import io.github.ansonrock777.payments.job.JobHandler.Cancelled;
import io.github.ansonrock777.payments.job.JobHandler.Dead;
import io.github.ansonrock777.payments.job.JobHandler.Done;
import io.github.ansonrock777.payments.job.JobHandler.Outcome;
import io.github.ansonrock777.payments.job.JobHandler.Retry;
import java.time.Clock;
import java.time.Duration;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.random.RandomGenerator;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * Runs one job: claim it (short transaction), do the work (no transaction), write down the result (short
 * transaction). If we die in between, the lease runs out and the job is run again. So every job runs at
 * least once, never "exactly once", and the other side has to recognise repeats.
 */
@Component
public class JobWorker {

    private static final Logger log = LoggerFactory.getLogger(JobWorker.class);

    private final JobRepository jobs;
    private final Clock clock;
    private final Duration lease;
    private final CrashPoints crash;
    private final Map<JobType, JobHandler> handlers = new EnumMap<>(JobType.class);

    JobWorker(
            JobRepository jobs,
            Clock clock,
            List<JobHandler> handlers,
            CrashPoints crash,
            @Value("${payments.jobs.lease}") Duration lease,
            @Value("${payments.http.connect-timeout}") Duration connect,
            @Value("${payments.http.read-timeout}") Duration read) {
        this.jobs = jobs;
        this.clock = clock;
        this.crash = crash;
        this.lease = checkedLease(lease, connect, read);
        handlers.forEach(h -> this.handlers.put(h.type(), h));
    }

    /** One job makes at most two calls. With a shorter lease, every slow call would be done twice. */
    static Duration checkedLease(Duration lease, Duration connect, Duration read) {
        if (lease.compareTo(connect.plus(read).multipliedBy(2)) <= 0) {
            throw new IllegalStateException("payments.jobs.lease must be longer than two slow HTTP calls");
        }
        return lease;
    }

    /** @return false if the job is not due, is blocked, or somebody else has it */
    public boolean run(long id) {
        Job job = jobs.claim(id, clock.instant(), lease).orElse(null);
        if (job == null) {
            return false;
        }
        crash.reached("job-claimed", job.type());
        Outcome outcome;
        try {
            outcome = handlers.get(job.type()).run(job);
        } catch (RuntimeException e) {
            log.error("Job {} {} failed", job.id(), job.type(), e);
            outcome = new Retry("Unexpected error, see the log: " + e.getClass().getSimpleName());
        }
        crash.reached("job-worked", job.type());
        if (!writeDown(job, outcome)) {
            log.warn("Job {} {} took too long and belongs to another worker now", job.id(), job.type());
        }
        return true;
    }

    private boolean writeDown(Job job, Outcome outcome) {
        return switch (outcome) {
            case Done() -> jobs.finish(job, "DONE", null, clock.instant());
            case Cancelled(String reason) -> jobs.finish(job, "CANCELLED", reason, clock.instant());
            case Dead(String reason) -> die(job, reason);
            case Retry(String reason, Duration atLeast) -> {
                if (job.type().givesUpAfter(job.attempts())) {
                    yield die(job, reason);
                }
                Duration wait = job.type().backoff().delay(job.attempts(), RandomGenerator.getDefault());
                if (atLeast != null && atLeast.compareTo(wait) > 0) {
                    wait = atLeast;
                }
                yield jobs.retryAt(job, clock.instant().plus(wait), reason);
            }
        };
    }

    private boolean die(Job job, String reason) {
        log.error("Job {} {} is dead after {} tries: {}", job.id(), job.type(), job.attempts(), reason);
        return jobs.finish(job, "DEAD", reason, clock.instant());
    }
}
