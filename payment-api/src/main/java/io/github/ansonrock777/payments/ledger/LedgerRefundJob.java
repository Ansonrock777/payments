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

/** Writes a refund into the ledger. Waits for the capture's entry, or the account could be too empty. */
@Component
class LedgerRefundJob implements JobHandler {

    private final PaymentRepository payments;
    private final MerchantRepository merchants;
    private final LedgerClient ledger;

    LedgerRefundJob(PaymentRepository payments, MerchantRepository merchants, LedgerClient ledger) {
        this.payments = payments;
        this.merchants = merchants;
        this.ledger = ledger;
    }

    @Override
    public JobType type() {
        return JobType.LEDGER_REFUND;
    }

    @Override
    public Outcome run(Job job) {
        Payment payment = payments.get(job.paymentId());
        var entry = new LedgerClient.Entry(
                merchants.ledgerAccountId(payment.merchantId()),
                payment.amountPaise(),
                payment.refundReference(),
                "Refund of " + payment.publicId());
        return switch (ledger.withdraw(PaymentJobs.ledgerRefundKey(payment), entry)) {
            case Written() -> new Done();
            case TryLater(var reason, var atLeast) -> new Retry(reason, atLeast);
            case KeyConflict(var reason) -> new Dead(reason);
            // The bank has already paid the customer back, so this cannot be undone. Usually the shop has
            // taken its money out. Staff sort that out and press "retry".
            case Refused(var reason) -> new Dead(reason);
        };
    }
}
