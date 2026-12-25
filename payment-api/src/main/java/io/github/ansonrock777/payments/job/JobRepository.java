package io.github.ansonrock777.payments.job;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Duration;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/** The jobs table. The time always comes from the caller, so tests can move the clock. */
@Repository
public class JobRepository {

    /** Due and not blocked by another job; or taken by a worker that stopped answering. */
    private static final String CAN_RUN = """
            ((j.status = 'READY' AND j.run_at <= :now) OR (j.status = 'RUNNING' AND j.leased_until <= :now))
            AND NOT EXISTS (
                SELECT 1 FROM job_dependencies d JOIN jobs other ON other.id = d.depends_on_id
                WHERE d.job_id = j.id AND other.status <> 'DONE')
            """;

    private final JdbcClient jdbc;

    JobRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    /** MANDATORY: a job is always saved together with the change it belongs to, or not at all. */
    @Transactional(propagation = Propagation.MANDATORY)
    public void add(JobType type, Long paymentId, String dedupeKey, Instant runAt, String data) {
        jdbc.sql("""
                        INSERT INTO jobs (type, payment_id, dedupe_key, run_at, data)
                        VALUES (:type, :payment, :key, :runAt, :data::jsonb)
                        ON CONFLICT (dedupe_key) DO NOTHING
                        """)
                .param("type", type.name())
                .param("payment", paymentId)
                .param("key", dedupeKey)
                .param("runAt", utc(runAt))
                .param("data", data)
                .update();
    }

    /** {@code key} may only run once {@code dependsOnKey} is done. */
    @Transactional(propagation = Propagation.MANDATORY)
    public void addDependency(String key, String dependsOnKey) {
        jdbc.sql("""
                        INSERT INTO job_dependencies (job_id, depends_on_id)
                        SELECT a.id, b.id FROM jobs a, jobs b WHERE a.dedupe_key = :key AND b.dedupe_key = :on
                        ON CONFLICT DO NOTHING
                        """).param("key", key).param("on", dependsOnKey).update();
    }

    public boolean exists(String dedupeKey) {
        return jdbc.sql("SELECT EXISTS (SELECT 1 FROM jobs WHERE dedupe_key = :key)")
                .param("key", dedupeKey)
                .query(Boolean.class)
                .single();
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public void cancel(String dedupeKey, String reason, Instant now) {
        jdbc.sql("""
                        UPDATE jobs SET status = 'CANCELLED', last_error = :reason, finished_at = :now
                        WHERE dedupe_key = :key AND status IN ('READY', 'DEAD')
                        """)
                .param("reason", reason)
                .param("now", utc(now))
                .param("key", dedupeKey)
                .update();
    }

    public List<Long> findDue(Instant now, int limit) {
        return jdbc.sql("SELECT j.id FROM jobs j WHERE " + CAN_RUN + " ORDER BY j.run_at, j.id LIMIT :limit")
                .param("now", utc(now))
                .param("limit", limit)
                .query(Long.class)
                .list();
    }

    /**
     * Takes the job for {@code lease} long. Two workers may try at the same moment: SKIP LOCKED makes the
     * second one see nothing and go on, instead of waiting for the first.
     */
    @Transactional
    public Optional<Job> claim(long id, Instant now, Duration lease) {
        return jdbc.sql("""
                        UPDATE jobs SET status = 'RUNNING', attempts = attempts + 1,
                                        lease_token = :token, leased_until = :until
                        WHERE id = (SELECT j.id FROM jobs j WHERE j.id = :id AND %s FOR UPDATE OF j SKIP LOCKED)
                        RETURNING *
                        """.formatted(CAN_RUN))
                .param("token", UUID.randomUUID())
                .param("until", utc(now.plus(lease)))
                .param("id", id)
                .param("now", utc(now))
                .query(JobRepository::map)
                .optional();
    }

    /** @return false if the lease ran out and somebody else has the job now; then nothing is changed */
    @Transactional
    public boolean finish(Job job, String status, String error, Instant now) {
        return jdbc.sql("""
                        UPDATE jobs SET status = :status, last_error = :error, finished_at = :now,
                                        lease_token = NULL, leased_until = NULL
                        WHERE id = :id AND lease_token = :token
                        """)
                        .param("status", status)
                        .param("error", error)
                        .param("now", utc(now))
                        .param("id", job.id())
                        .param("token", job.leaseToken())
                        .update()
                == 1;
    }

    /** Same rule as {@link #finish}: only with the token of the current lease. */
    @Transactional
    public boolean retryAt(Job job, Instant runAt, String error) {
        return jdbc.sql("""
                        UPDATE jobs SET status = 'READY', run_at = :runAt, last_error = :error,
                                        lease_token = NULL, leased_until = NULL
                        WHERE id = :id AND lease_token = :token
                        """)
                        .param("runAt", utc(runAt))
                        .param("error", error)
                        .param("id", job.id())
                        .param("token", job.leaseToken())
                        .update()
                == 1;
    }

    /** Gives a dead job all its tries back. The last error stays readable until the next try. */
    @Transactional(propagation = Propagation.MANDATORY)
    public boolean revive(long id, Instant now) {
        return jdbc.sql("""
                        UPDATE jobs SET status = 'READY', run_at = :now, attempts = 0, finished_at = NULL
                        WHERE id = :id AND status = 'DEAD'
                        """).param("now", utc(now)).param("id", id).update() == 1;
    }

    static OffsetDateTime utc(Instant instant) {
        return instant.atOffset(ZoneOffset.UTC);
    }

    private static Job map(ResultSet rs, int row) throws SQLException {
        return new Job(
                rs.getLong("id"),
                JobType.valueOf(rs.getString("type")),
                rs.getObject("payment_id", Long.class),
                rs.getString("data"),
                rs.getInt("attempts"),
                rs.getObject("lease_token", UUID.class));
    }
}
