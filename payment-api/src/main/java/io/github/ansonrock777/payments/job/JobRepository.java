package io.github.ansonrock777.payments.job;

import io.github.ansonrock777.payments.job.algorithm.TopologicalSort;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Duration;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * The jobs table. The time always comes from the caller, so tests can move the clock. Whenever a job may have
 * become ready, a {@link DueJob} event tells the scheduler after the commit.
 */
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
    private final ApplicationEventPublisher events;

    JobRepository(JdbcClient jdbc, ApplicationEventPublisher events) {
        this.jdbc = jdbc;
        this.events = events;
    }

    /** MANDATORY: a job is always saved together with the change it belongs to, or not at all. */
    @Transactional(propagation = Propagation.MANDATORY)
    public void add(JobType type, Long paymentId, String dedupeKey, Instant runAt, String data) {
        addAll(List.of(new NewJob(type, paymentId, dedupeKey, runAt, data, List.of())));
    }

    /**
     * Saves jobs that may wait for each other, in any order. If they wait in a circle, nothing is saved. A
     * stored job never gets something new to wait for, so a circle can only be inside one call.
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public void addAll(List<NewJob> newJobs) {
        Map<String, NewJob> byKey = new LinkedHashMap<>();
        newJobs.forEach(j -> byKey.put(j.key(), j));
        Map<String, List<String>> waitsFor = new LinkedHashMap<>();
        byKey.forEach((key, j) ->
                waitsFor.put(key, j.after().stream().filter(byKey::containsKey).toList()));
        for (String key : TopologicalSort.sort(waitsFor)) {
            NewJob job = byKey.get(key);
            insert(job).ifPresent(id -> {
                job.after().forEach(other -> link(id, other));
                events.publishEvent(new DueJob(job.runAt(), id));
            });
        }
    }

    private Optional<Long> insert(NewJob job) {
        return jdbc.sql("""
                        INSERT INTO jobs (type, payment_id, dedupe_key, run_at, data)
                        VALUES (:type, :payment, :key, :runAt, :data::jsonb)
                        ON CONFLICT (dedupe_key) DO NOTHING RETURNING id
                        """)
                .param("type", job.type().name())
                .param("payment", job.paymentId())
                .param("key", job.key())
                .param("runAt", utc(job.runAt()))
                .param("data", job.data())
                .query(Long.class)
                .optional();
    }

    private void link(long id, String dependsOnKey) {
        int links = jdbc.sql("""
                        INSERT INTO job_dependencies (job_id, depends_on_id)
                        SELECT :id, id FROM jobs WHERE dedupe_key = :on
                        """).param("id", id).param("on", dependsOnKey).update();
        if (links == 0) {
            throw new IllegalArgumentException("job " + dependsOnKey + " is not there to wait for");
        }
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

    /** What can run until then, the earliest first. A job that somebody works on counts from the end of its lease. */
    List<DueJob> findUpcoming(Instant until, int limit) {
        return jdbc.sql("""
                        SELECT j.id, CASE j.status WHEN 'READY' THEN j.run_at ELSE j.leased_until END AS due_at
                        FROM jobs j WHERE %s ORDER BY due_at, j.id LIMIT :limit
                        """.formatted(CAN_RUN))
                .param("now", utc(until))
                .param("limit", limit)
                .query(JobRepository::mapDue)
                .list();
    }

    /** Jobs that were saved before then and are not finished. Dead ones do not count, nobody works on them. */
    public int countOpen(Set<JobType> types, Instant savedBefore) {
        return jdbc.sql("""
                        SELECT count(*) FROM jobs
                        WHERE status IN ('READY', 'RUNNING') AND type IN (:types) AND created_at < :before
                        """)
                .param("types", types.stream().map(Enum::name).toList())
                .param("before", utc(savedBefore))
                .query(Integer.class)
                .single();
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
        boolean ours = jdbc.sql("""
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
        if (ours && status.equals("DONE")) {
            jdbc.sql("""
                            SELECT j.id, j.run_at AS due_at FROM job_dependencies d JOIN jobs j ON j.id = d.job_id
                            WHERE d.depends_on_id = :id AND j.status = 'READY'
                            """)
                    .param("id", job.id())
                    .query(JobRepository::mapDue)
                    .list()
                    .forEach(events::publishEvent);
        }
        return ours;
    }

    /** Same rule as {@link #finish}: only with the token of the current lease. */
    @Transactional
    public boolean retryAt(Job job, Instant runAt, String error) {
        boolean ours = jdbc.sql("""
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
        if (ours) {
            events.publishEvent(new DueJob(runAt, job.id()));
        }
        return ours;
    }

    /** Gives a dead job all its tries back. The last error stays readable until the next try. */
    @Transactional(propagation = Propagation.MANDATORY)
    public boolean revive(long id, Instant now) {
        boolean revived = jdbc.sql("""
                        UPDATE jobs SET status = 'READY', run_at = :now, attempts = 0, finished_at = NULL
                        WHERE id = :id AND status = 'DEAD'
                        """).param("now", utc(now)).param("id", id).update() == 1;
        if (revived) {
            events.publishEvent(new DueJob(now, id));
        }
        return revived;
    }

    static OffsetDateTime utc(Instant instant) {
        return instant.atOffset(ZoneOffset.UTC);
    }

    private static DueJob mapDue(ResultSet rs, int row) throws SQLException {
        return new DueJob(rs.getObject("due_at", OffsetDateTime.class).toInstant(), rs.getLong("id"));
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
