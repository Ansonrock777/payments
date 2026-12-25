package io.github.ansonrock777.payments.idempotency;

import io.github.ansonrock777.payments.payment.algorithm.BankOperation;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/** The table that remembers which requests we have already seen, and what we answered. */
@Repository
@Transactional(propagation = Propagation.MANDATORY)
public class IdempotencyKeys {

    /** {@code responseBody} is null while the request is still being worked on. */
    public record Seen(String requestHash, long paymentId, String responseBody) {

        public boolean isDone() {
            return responseBody != null;
        }
    }

    private final JdbcClient jdbc;

    IdempotencyKeys(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    /**
     * @return true if this key is new. If another request is inserting the same key right now, this waits
     *     until that one commits (then false) or rolls back (then true).
     */
    public boolean insert(long merchantId, String key, BankOperation operation, String requestHash) {
        return jdbc.sql("""
                        INSERT INTO idempotency_keys (merchant_id, key, operation, request_hash)
                        VALUES (:merchant, :key, :operation, :hash)
                        ON CONFLICT (merchant_id, key) DO NOTHING
                        """)
                        .param("merchant", merchantId)
                        .param("key", key)
                        .param("operation", operation.name())
                        .param("hash", requestHash)
                        .update()
                == 1;
    }

    /**
     * Must be its own statement after {@link #insert} said false. In READ COMMITTED every statement sees
     * what was committed before it began, so this one sees the row that the insert only bumped into.
     */
    public Seen find(long merchantId, String key) {
        return jdbc.sql("""
                        SELECT request_hash, payment_id, response_body FROM idempotency_keys
                        WHERE merchant_id = :merchant AND key = :key
                        """)
                .param("merchant", merchantId)
                .param("key", key)
                .query((rs, n) ->
                        new Seen(rs.getString("request_hash"), rs.getLong("payment_id"), rs.getString("response_body")))
                .single();
    }

    public void attach(long merchantId, String key, long paymentId, int attempt) {
        jdbc.sql("""
                        UPDATE idempotency_keys SET payment_id = :payment, attempt = :attempt
                        WHERE merchant_id = :merchant AND key = :key
                        """)
                .param("payment", paymentId)
                .param("attempt", attempt)
                .param("merchant", merchantId)
                .param("key", key)
                .update();
    }

    /** Saves the answer under the key that started this work. A refund by the saga has no key: 0 rows is fine. */
    public void complete(long paymentId, BankOperation operation, int attempt, String responseBody) {
        jdbc.sql("""
                        UPDATE idempotency_keys SET status = 'DONE', response_body = :body
                        WHERE payment_id = :payment AND operation = :operation AND attempt = :attempt
                          AND status = 'IN_PROGRESS'
                        """)
                .param("body", responseBody)
                .param("payment", paymentId)
                .param("operation", operation.name())
                .param("attempt", attempt)
                .update();
    }
}
