package io.github.ansonrock777.payments.bank;

import io.github.ansonrock777.payments.common.ApiProblem;
import io.github.ansonrock777.payments.payment.Cause;
import io.github.ansonrock777.payments.payment.Payment;
import io.github.ansonrock777.payments.payment.PaymentFinisher;
import io.github.ansonrock777.payments.payment.PaymentRepository;
import io.github.ansonrock777.payments.payment.algorithm.BankKey;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** The bank tells us a result by itself. It may come twice, late, or before the answer to our own call. */
@Service
public class BankEvents {

    enum Outcome {
        APPROVED,
        REFUSED
    }

    record Event(
            String eventId, String bankKey, Outcome outcome, String bankPaymentId, String reference, String reason) {}

    private static final Logger log = LoggerFactory.getLogger(BankEvents.class);

    private final JdbcClient jdbc;
    private final PaymentRepository payments;
    private final PaymentFinisher finisher;

    BankEvents(JdbcClient jdbc, PaymentRepository payments, PaymentFinisher finisher) {
        this.jdbc = jdbc;
        this.payments = payments;
        this.finisher = finisher;
    }

    @Transactional
    void handle(Event event) {
        if (event.eventId() == null || event.bankKey() == null || event.outcome() == null) {
            throw ApiProblem.badRequest("The message is not a valid bank event.");
        }
        if (!isNew(event)) {
            return;
        }
        BankKey key = BankKey.parse(event.bankKey())
                .orElseThrow(() -> ApiProblem.badRequest("The message is not a valid bank event."));
        Payment payment = payments.findForBank(key.paymentId())
                .orElseThrow(() -> ApiProblem.notFound("There is no such payment."));
        // The message names the operation and the try. It never says "the state is now CAPTURED": during a
        // refund, a late "capture succeeded" would then look like a legal way back from REFUNDING.
        var answer = new BankAnswer.Known(
                event.outcome() == Outcome.APPROVED, event.bankPaymentId(), event.reference(), event.reason());
        if (!finisher.finish(payment.id(), key, answer, Cause.CALLBACK)) {
            log.info("Bank event {} for {} is old news", event.eventId(), key);
        }
    }

    private boolean isNew(Event event) {
        return jdbc.sql("INSERT INTO bank_events (event_id, bank_key) VALUES (:id, :key) ON CONFLICT DO NOTHING")
                        .param("id", event.eventId())
                        .param("key", event.bankKey())
                        .update()
                == 1;
    }
}
