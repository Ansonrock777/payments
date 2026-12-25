package io.github.ansonrock777.payments.support;

import io.github.ansonrock777.payments.merchant.MerchantService;
import io.github.ansonrock777.payments.payment.Cause;
import io.github.ansonrock777.payments.payment.Payment;
import io.github.ansonrock777.payments.payment.PaymentRepository;
import io.github.ansonrock777.payments.payment.algorithm.PaymentState;
import java.util.List;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.springframework.transaction.support.TransactionTemplate;

/** Test data. Every test makes its own shop, because rows can never be deleted. */
public class PaymentFixtures {

    public static final String STAFF = "staff";
    public static final String STAFF_PASSWORD = "test-staff-password";

    public record Shop(long id, String apiKey, String signingSecret) {

        /** Sends this shop's API key with a request. */
        public RequestPostProcessor key() {
            return bearer(apiKey);
        }
    }

    private final JdbcClient jdbc;
    private final TransactionTemplate tx;
    private final MerchantService merchants;
    private final PaymentRepository payments;

    public PaymentFixtures(
            JdbcClient jdbc, TransactionTemplate tx, MerchantService merchants, PaymentRepository payments) {
        this.jdbc = jdbc;
        this.tx = tx;
        this.merchants = merchants;
        this.payments = payments;
    }

    public static RequestPostProcessor bearer(String key) {
        return request -> {
            request.addHeader("Authorization", "Bearer " + key);
            return request;
        };
    }

    public Shop newShop() {
        return newShop(null);
    }

    public Shop newShop(String webhookUrl) {
        return newShop(webhookUrl, 7);
    }

    public Shop newShop(String webhookUrl, long ledgerAccountId) {
        var shop = merchants.create(STAFF, "Test shop", webhookUrl, ledgerAccountId);
        return new Shop(shop.id(), shop.apiKey(), shop.signingSecret());
    }

    public Payment newPayment(Shop shop) {
        return tx.execute(s -> payments.create(shop.id(), 49_900, "tok_ok", "order-1"));
    }

    /** Walks a new payment through these states, one legal move at a time. */
    public Payment newPayment(Shop shop, PaymentState... path) {
        Payment payment = newPayment(shop);
        PaymentState from = PaymentState.CREATED;
        for (PaymentState to : path) {
            move(payment.id(), from, to);
            from = to;
        }
        return payments.get(payment.id());
    }

    public boolean move(long id, PaymentState from, PaymentState to) {
        return tx.execute(s -> payments.move(id, from, to, Cause.API));
    }

    /** For example "null>CREATED", "CREATED>AUTHORISING". */
    public List<String> history(long paymentId) {
        return jdbc.sql(
                        "SELECT coalesce(from_state, 'null') || '>' || to_state FROM payment_history WHERE payment_id = :id ORDER BY id")
                .param("id", paymentId)
                .query(String.class)
                .list();
    }
}
