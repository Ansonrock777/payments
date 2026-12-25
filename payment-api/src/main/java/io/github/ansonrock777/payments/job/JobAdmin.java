package io.github.ansonrock777.payments.job;

import io.github.ansonrock777.payments.audit.AuditLog;
import io.github.ansonrock777.payments.common.ApiProblem;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Clock;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.List;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** What staff can see of the jobs, and the one thing they can do: try a dead one again. */
@Service
public class JobAdmin {

    private static final String SELECT =
            "SELECT j.*, p.public_id FROM jobs j LEFT JOIN payments p ON p.id = j.payment_id ";

    private final JdbcClient jdbc;
    private final JobRepository jobs;
    private final AuditLog audit;
    private final Clock clock;

    JobAdmin(JdbcClient jdbc, JobRepository jobs, AuditLog audit, Clock clock) {
        this.jdbc = jdbc;
        this.jobs = jobs;
        this.audit = audit;
        this.clock = clock;
    }

    /** The newest 100. Fix those first and the rest moves up. */
    public List<JobView> dead() {
        return jdbc.sql(SELECT + "WHERE j.status = 'DEAD' ORDER BY j.id DESC LIMIT 100")
                .query(JobAdmin::map)
                .list();
    }

    public List<JobView> ofPayment(long paymentId) {
        return jdbc.sql(SELECT + "WHERE j.payment_id = :id ORDER BY j.id")
                .param("id", paymentId)
                .query(JobAdmin::map)
                .list();
    }

    /** Two staff members may click at once: the guarded update lets one win, the other gets 409. */
    @Transactional
    public JobView retry(String staff, long id) {
        JobView before = find(id);
        if (!jobs.revive(id, clock.instant())) {
            throw ApiProblem.conflict("Only a dead job can be tried again. This one is %s.".formatted(before.status()));
        }
        audit.record(staff, "RETRY_JOB", "job", id);
        return find(id);
    }

    private JobView find(long id) {
        return jdbc.sql(SELECT + "WHERE j.id = :id")
                .param("id", id)
                .query(JobAdmin::map)
                .optional()
                .orElseThrow(() -> ApiProblem.notFound("There is no such job."));
    }

    private static JobView map(ResultSet rs, int row) throws SQLException {
        return new JobView(
                rs.getLong("id"),
                JobType.valueOf(rs.getString("type")),
                rs.getString("public_id"),
                rs.getString("status"),
                rs.getInt("attempts"),
                instant(rs, "run_at"),
                rs.getString("last_error"),
                instant(rs, "created_at"),
                instant(rs, "finished_at"));
    }

    private static Instant instant(ResultSet rs, String column) throws SQLException {
        OffsetDateTime at = rs.getObject(column, OffsetDateTime.class);
        return at == null ? null : at.toInstant();
    }
}
