package io.github.ansonrock777.payments.payment;

import io.github.ansonrock777.payments.common.ApiProblem;
import io.github.ansonrock777.payments.job.JobAdmin;
import io.github.ansonrock777.payments.job.JobView;
import io.github.ansonrock777.payments.payment.algorithm.PaymentState;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Clock;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;

/** What staff can see of the payments, of all shops. It only reads. */
@Service
class PaymentAdmin {

    static final int PAGE = 50;

    private static final String SELECT =
            "SELECT p.*, m.name AS shop FROM payments p JOIN merchants m ON m.id = p.merchant_id ";

    private final JdbcClient jdbc;
    private final JobAdmin jobs;
    private final Clock clock;

    record PaymentRow(
            String id, Instant createdAt, String shop, String reference, PaymentState state, long amountPaise) {}

    /** The two counts are for all payments, whatever the filter. */
    record PaymentPage(List<PaymentRow> items, boolean more, int waiting, int deadJobs) {}

    record PaymentStep(PaymentState from, PaymentState state, Cause cause, Instant at) {}

    /** @param now our clock, because the clock of the browser may be wrong */
    record PaymentDetail(
            PaymentRow payment,
            String failureReason,
            String bankPaymentId,
            String captureReference,
            String refundReference,
            List<PaymentStep> history,
            List<JobView> jobs,
            Instant now) {}

    PaymentAdmin(JdbcClient jdbc, JobAdmin jobs, Clock clock) {
        this.jdbc = jdbc;
        this.jobs = jobs;
        this.clock = clock;
    }

    /**
     * The newest first. New payments arrive all the time, so "page 2" would show some rows twice. "Older than
     * this one" always means the same.
     *
     * @param states empty means all
     * @param before the last payment that the caller has, or null
     */
    PaymentPage list(Set<PaymentState> states, String before) {
        Set<PaymentState> wanted = states.isEmpty() ? EnumSet.allOf(PaymentState.class) : states;
        List<PaymentRow> rows = jdbc.sql(SELECT + """
                        WHERE p.state IN (:states)
                          AND (:before::text IS NULL OR p.id < (SELECT id FROM payments WHERE public_id = :before))
                        ORDER BY p.id DESC LIMIT :limit
                        """)
                .param("states", wanted.stream().map(Enum::name).toList())
                .param("before", before)
                .param("limit", PAGE + 1) // one more, to know if there is an older one
                .query(PaymentAdmin::row)
                .list();
        boolean more = rows.size() > PAGE;
        return new PaymentPage(more ? rows.subList(0, PAGE) : rows, more, countWaiting(), jobs.countDead());
    }

    PaymentDetail find(String publicId) {
        Payment payment = jdbc.sql("SELECT * FROM payments WHERE public_id = :id")
                .param("id", publicId)
                .query(PaymentRepository::map)
                .optional()
                .orElseThrow(() -> ApiProblem.notFound("There is no payment with this ID."));
        return new PaymentDetail(
                jdbc.sql(SELECT + "WHERE p.id = :id")
                        .param("id", payment.id())
                        .query(PaymentAdmin::row)
                        .single(),
                payment.failureReason(),
                payment.bankPaymentId(),
                payment.captureReference(),
                payment.refundReference(),
                history(payment.id()),
                jobs.ofPayment(payment.id()),
                clock.instant());
    }

    private List<PaymentStep> history(long id) {
        return jdbc.sql("SELECT * FROM payment_history WHERE payment_id = :id ORDER BY id")
                .param("id", id)
                .query((rs, n) -> {
                    String from = rs.getString("from_state");
                    return new PaymentStep(
                            from == null ? null : PaymentState.valueOf(from),
                            PaymentState.valueOf(rs.getString("to_state")),
                            Cause.valueOf(rs.getString("cause")),
                            rs.getObject("at", OffsetDateTime.class).toInstant());
                })
                .list();
    }

    /** The states are written out, so that Postgres can use the small index on waiting payments. */
    private int countWaiting() {
        return jdbc.sql(
                        "SELECT count(*) FROM payments WHERE state IN ('AUTHORISING', 'CAPTURING', 'REFUNDING', 'VOIDING')")
                .query(Integer.class)
                .single();
    }

    private static PaymentRow row(ResultSet rs, int n) throws SQLException {
        return new PaymentRow(
                rs.getString("public_id"),
                rs.getObject("created_at", OffsetDateTime.class).toInstant(),
                rs.getString("shop"),
                rs.getString("reference"),
                PaymentState.valueOf(rs.getString("state")),
                rs.getLong("amount_paise"));
    }
}
