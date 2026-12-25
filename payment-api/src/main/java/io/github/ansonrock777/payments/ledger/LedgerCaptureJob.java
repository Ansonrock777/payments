package io.github.ansonrock777.payments.ledger;

import io.github.ansonrock777.payments.job.Job;
import io.github.ansonrock777.payments.job.JobHandler;
import io.github.ansonrock777.payments.job.JobType;
import io.github.ansonrock777.payments.ledger.LedgerClient.KeyConflict;
import io.github.ansonrock777.payments.ledger.LedgerClient.Refused;
import io.github.ansonrock777.payments.ledger.LedgerClient.TryLater;
import io.github.ansonrock777.payments.ledger.LedgerClient.Written;
import io.github.ansonrock777.payments.merchant.MerchantRepository;
import io.github.ansonrock777.payments.payment.Payment;
import io.github.ansonrock777.payments.payment.PaymentJobs;
import io.github.ansonrock777.payments.payment.PaymentRepository;
import org.springframework.stereotype.Component;

/** Writes a capture into the ledger: the shop now owns this money. */
@Component
class LedgerCaptureJob implements JobHandler {

    private final PaymentRepository payments;
    private final MerchantRepository merchants;
    private final LedgerClient ledger;
    private final PaymentJobs paymentJobs;

    LedgerCaptureJob(
            PaymentRepository payments, MerchantRepository merchants, LedgerClient ledger, PaymentJobs paymentJobs) {
        this.payments = payments;
        this.merchants = merchants;
        this.ledger = ledger;
        this.paymentJobs = paymentJobs;
    }

    @Override
    public JobType type() {
        return JobType.LEDGER_CAPTURE;
    }

    @Override
    public Outcome run(Job job) {
        Payment payment = payments.get(job.paymentId());
        var entry = new LedgerClient.Entry(
                merchants.ledgerAccountId(payment.merchantId()),
                payment.amountPaise(),
                payment.captureReference(),
                "Payment " + payment.publicId());
        return switch (ledger.deposit(PaymentJobs.ledgerCaptureKey(payment), entry)) {
            case Written w -> new Done();
            case TryLater(var reason, var atLeast) -> new Retry(reason, atLeast);
            case KeyConflict(var reason) -> new Dead(reason);
            case Refused(var reason) -> {
                // The customer has paid, but the shop can never receive it. Undo the first step.
                paymentJobs.startSaga(payment.id());
                yield new Cancelled(reason + " The customer gets the money back.");
            }
        };
    }
}
