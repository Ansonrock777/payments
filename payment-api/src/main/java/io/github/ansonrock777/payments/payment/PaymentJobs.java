package io.github.ansonrock777.payments.payment;

import io.github.ansonrock777.payments.common.Crypto;
import io.github.ansonrock777.payments.job.JobRepository;
import io.github.ansonrock777.payments.job.JobType;
import io.github.ansonrock777.payments.job.NewJob;
import io.github.ansonrock777.payments.merchant.MerchantRepository;
import io.github.ansonrock777.payments.payment.algorithm.BankOperation;
import io.github.ansonrock777.payments.payment.algorithm.PaymentState;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.json.JsonMapper;

/** Which jobs follow from which change. Always inside the transaction that makes the change (outbox). */
@Component
@Transactional(propagation = Propagation.MANDATORY)
public class PaymentJobs {

    /** The message a shop gets. {@code id} is the same on every retry. */
    record Event(String id, String type, String paymentId, PaymentState state, long amountPaise, Instant at) {}

    private final JobRepository jobs;
    private final PaymentRepository payments;
    private final MerchantRepository merchants;
    private final JsonMapper json;
    private final Clock clock;
    private final Duration checkAfter;
    private final Duration holdFor;

    PaymentJobs(
            JobRepository jobs,
            PaymentRepository payments,
            MerchantRepository merchants,
            JsonMapper json,
            Clock clock,
            @Value("${payments.recovery.check-after}") Duration checkAfter,
            @Value("${payments.expiry.hold-for}") Duration holdFor) {
        this.jobs = jobs;
        this.payments = payments;
        this.merchants = merchants;
        this.json = json;
        this.clock = clock;
        this.checkAfter = checkAfter;
        this.holdFor = holdFor;
    }

    public static String ledgerCaptureKey(Payment payment) {
        return payment.publicId() + ":ledger:capture";
    }

    public static String ledgerRefundKey(Payment payment) {
        return payment.publicId() + ":ledger:refund";
    }

    private static String sagaKey(Payment payment) {
        return payment.publicId() + ":saga";
    }

    private static String checkKey(Payment payment, BankOperation operation) {
        return payment.bankKey(operation) + ":check";
    }

    /** We are about to ask the bank. If no answer is saved by then, this job asks what became of it. */
    void afterStart(Payment payment, BankOperation operation) {
        jobs.add(
                JobType.CHECK_BANK,
                payment.id(),
                checkKey(payment, operation),
                clock.instant().plus(checkAfter),
                "{}");
    }

    /** Only the caller whose update changed the row may call this, so nothing is ever queued twice. */
    void afterFinish(Payment payment, BankOperation operation, boolean approved) {
        Instant now = clock.instant();
        // Otherwise it would wake up during the next operation and ask about that one, too early and twice.
        jobs.cancel(checkKey(payment, operation), null, now);
        if (approved) {
            switch (operation) {
                case AUTHORISE ->
                    jobs.add(
                            JobType.EXPIRE_HOLD, payment.id(), payment.publicId() + ":expire", now.plus(holdFor), "{}");
                case CAPTURE -> jobs.add(JobType.LEDGER_CAPTURE, payment.id(), ledgerCaptureKey(payment), now, "{}");
                case REFUND -> {
                    // With a saga, the ledger never got the capture. Then it must not get the refund either.
                    if (!jobs.exists(sagaKey(payment))) {
                        jobs.addAll(List.of(new NewJob(
                                JobType.LEDGER_REFUND,
                                payment.id(),
                                ledgerRefundKey(payment),
                                now,
                                "{}",
                                List.of(ledgerCaptureKey(payment)))));
                    }
                }
                case VOID -> {} // no money moved, so the ledger has nothing to write
            }
        }
        tellShop(payment, operation, approved, now);
    }

    /** The ledger refused a capture for good: give the customer the money back. */
    @Transactional
    public void startSaga(long paymentId) {
        // The lock keeps a refund by the shop from finishing between the two steps below.
        Payment payment = payments.lock(paymentId);
        Instant now = clock.instant();
        jobs.add(JobType.SAGA_REFUND, paymentId, sagaKey(payment), now, "{}");
        jobs.cancel(ledgerRefundKey(payment), "The ledger never accepted the capture.", now);
    }

    private void tellShop(Payment payment, BankOperation operation, boolean approved, Instant now) {
        if (!merchants.hasWebhook(payment.merchantId())) {
            return;
        }
        String type = "payment."
                + switch (operation) {
                    case AUTHORISE -> approved ? "authorised" : "failed";
                    case CAPTURE -> approved ? "captured" : "failed";
                    case REFUND -> approved ? "refunded" : "refund_refused";
                    case VOID -> approved ? "cancelled" : "cancel_refused";
                };
        var event = new Event(
                Crypto.randomId("evt_", 16), type, payment.publicId(), payment.state(), payment.amountPaise(), now);
        // The body is kept as one text inside the JSON, so every retry sends the same bytes.
        String data = json.writeValueAsString(Map.of("body", json.writeValueAsString(event)));
        jobs.add(JobType.WEBHOOK, payment.id(), payment.bankKey(operation) + ":webhook", now, data);
    }
}
