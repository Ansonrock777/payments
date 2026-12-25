package io.github.ansonrock777.payments.payment;

import io.github.ansonrock777.payments.common.Crypto;
import io.github.ansonrock777.payments.payment.algorithm.PaymentState;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.OffsetDateTime;
import java.util.Optional;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Repository
public class PaymentRepository {

    private final JdbcClient jdbc;

    PaymentRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public Payment create(long merchantId, long amountPaise, String customerToken, String reference) {
        Payment payment = jdbc.sql("""
                        INSERT INTO payments (public_id, merchant_id, amount_paise, customer_token, reference)
                        VALUES (:publicId, :merchant, :amount, :token, :reference) RETURNING *
                        """)
                .param("publicId", Crypto.randomId("pay_", 16))
                .param("merchant", merchantId)
                .param("amount", amountPaise)
                .param("token", customerToken)
                .param("reference", reference)
                .query(PaymentRepository::map)
                .single();
        addHistory(payment.id(), null, PaymentState.CREATED, Cause.API);
        return payment;
    }

    /** A shop only ever finds its own payments. */
    public Optional<Payment> find(long merchantId, String publicId) {
        return jdbc.sql("SELECT * FROM payments WHERE public_id = :publicId AND merchant_id = :merchant")
                .param("publicId", publicId)
                .param("merchant", merchantId)
                .query(PaymentRepository::map)
                .optional();
    }

    public Payment get(long id) {
        return jdbc.sql("SELECT * FROM payments WHERE id = :id")
                .param("id", id)
                .query(PaymentRepository::map)
                .single();
    }

    /**
     * The guarded update: the only way a payment changes state. {@code WHERE state = :from} lets exactly
     * one caller win. A second caller waits for the first one's row lock, then Postgres checks the WHERE
     * again, finds the new state and changes nothing.
     *
     * @return true if this call moved the payment, false if somebody else got there first
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public boolean move(long id, PaymentState from, PaymentState to, Cause cause) {
        if (!from.canMoveTo(to)) {
            throw new IllegalStateException("a payment cannot go from %s to %s".formatted(from, to));
        }
        int changed = jdbc.sql("""
                        UPDATE payments SET state = :to, updated_at = clock_timestamp()
                        WHERE id = :id AND state = :from
                        """)
                .param("id", id)
                .param("from", from.name())
                .param("to", to.name())
                .update();
        if (changed == 0) {
            return false;
        }
        addHistory(id, from, to, cause);
        return true;
    }

    private void addHistory(long id, PaymentState from, PaymentState to, Cause cause) {
        jdbc.sql(
                        "INSERT INTO payment_history (payment_id, from_state, to_state, cause) VALUES (:id, :from, :to, :cause)")
                .param("id", id)
                .param("from", from == null ? null : from.name())
                .param("to", to.name())
                .param("cause", cause.name())
                .update();
    }

    static Payment map(ResultSet rs, int row) throws SQLException {
        return new Payment(
                rs.getLong("id"),
                rs.getString("public_id"),
                rs.getLong("merchant_id"),
                rs.getLong("amount_paise"),
                rs.getString("customer_token"),
                rs.getString("reference"),
                PaymentState.valueOf(rs.getString("state")),
                rs.getString("bank_payment_id"),
                rs.getString("capture_reference"),
                rs.getString("refund_reference"),
                rs.getInt("refund_attempt"),
                rs.getInt("void_attempt"),
                rs.getString("failure_reason"),
                rs.getObject("created_at", OffsetDateTime.class).toInstant(),
                rs.getObject("updated_at", OffsetDateTime.class).toInstant());
    }
}
