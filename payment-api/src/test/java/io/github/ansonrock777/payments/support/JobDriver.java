package io.github.ansonrock777.payments.support;

import io.github.ansonrock777.payments.job.JobRepository;
import io.github.ansonrock777.payments.job.JobWorker;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.List;
import org.springframework.jdbc.core.simple.JdbcClient;

/** Runs the jobs of one payment, when the test wants it. The database is shared, so other jobs are left alone. */
public class JobDriver {

    /** For example LEDGER_CAPTURE READY 2. */
    public record Row(long id, String type, String status, int attempts, Instant runAt, String lastError) {

        @Override
        public String toString() {
            return type + " " + status;
        }
    }

    private final JobRepository jobs;
    private final JobWorker worker;
    private final TestClock clock;
    private final JdbcClient jdbc;

    JobDriver(JobRepository jobs, JobWorker worker, TestClock clock, JdbcClient jdbc) {
        this.jobs = jobs;
        this.worker = worker;
        this.clock = clock;
        this.jdbc = jdbc;
    }

    /** Runs what is due now, again and again until nothing is left to do at this moment. */
    public void runDue(String paymentId) {
        for (int round = 0; round < 50; round++) {
            boolean worked = false;
            for (Row row : of(paymentId)) {
                worked |= worker.run(row.id());
            }
            if (!worked) {
                return;
            }
        }
        throw new AssertionError("the jobs of " + paymentId + " never come to rest");
    }

    public List<Row> of(String paymentId) {
        return jdbc.sql("""
                        SELECT j.* FROM jobs j JOIN payments p ON p.id = j.payment_id
                        WHERE p.public_id = :id ORDER BY j.id
                        """)
                .param("id", paymentId)
                .query((rs, n) -> new Row(
                        rs.getLong("id"),
                        rs.getString("type"),
                        rs.getString("status"),
                        rs.getInt("attempts"),
                        rs.getObject("run_at", OffsetDateTime.class).toInstant(),
                        rs.getString("last_error")))
                .list();
    }

    public Row one(String paymentId, String type) {
        return of(paymentId).stream()
                .filter(r -> r.type().equals(type))
                .reduce((a, b) -> b)
                .orElseThrow(() -> new AssertionError("no " + type + " job"));
    }

    /** Moves the clock to the moment this job is due, runs it once, and says how long it had to wait. */
    public java.time.Duration runNext(String paymentId, String type) {
        Row row = one(paymentId, type);
        var wait = java.time.Duration.between(clock.instant(), row.runAt());
        if (wait.isPositive()) {
            clock.advance(wait.plusMillis(1));
        }
        if (!worker.run(row.id())) {
            throw new AssertionError(row + " did not run");
        }
        return wait;
    }

    /** Lets a dead worker's job look as it does right after the crash: claimed, and nobody working on it. */
    public io.github.ansonrock777.payments.job.Job claim(long id, java.time.Duration lease) {
        return jobs.claim(id, clock.instant(), lease).orElseThrow();
    }
}
