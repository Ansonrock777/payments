package io.github.ansonrock777.payments.payment;

import io.github.ansonrock777.payments.bank.BankAnswer;
import io.github.ansonrock777.payments.bank.BankClient;
import io.github.ansonrock777.payments.job.Job;
import io.github.ansonrock777.payments.job.JobHandler;
import io.github.ansonrock777.payments.job.JobType;
import io.github.ansonrock777.payments.payment.algorithm.BankKey;
import io.github.ansonrock777.payments.payment.algorithm.BankOperation;
import org.springframework.stereotype.Component;

/**
 * Asks the bank about a payment that never heard back. The job is saved before every bank call, so it is
 * there even if the app dies during the call. Mostly the answer came in time and there is nothing to do.
 */
@Component
public class PaymentRecovery implements JobHandler {

    private final PaymentRepository payments;
    private final PaymentFinisher finisher;
    private final BankClient bank;

    PaymentRecovery(PaymentRepository payments, PaymentFinisher finisher, BankClient bank) {
        this.payments = payments;
        this.finisher = finisher;
        this.bank = bank;
    }

    @Override
    public JobType type() {
        return JobType.CHECK_BANK;
    }

    @Override
    public Outcome run(Job job) {
        return recover(job.paymentId()) ? new Done() : new Retry("The bank gave no clear answer.");
    }

    /** @return true if the payment is not waiting any more */
    public boolean recover(long paymentId) {
        Payment payment = payments.get(paymentId);
        BankOperation operation = BankOperation.waitingIn(payment.state()).orElse(null);
        if (operation == null) {
            return true;
        }
        BankKey key = payment.bankKey(operation);
        BankAnswer answer = bank.status(key);
        if (answer instanceof BankAnswer.NeverSeen) {
            // The request got lost on the way. Send it again with the same key: if the first one turns up
            // after all, the bank sees the key twice and still does the work once.
            answer = bank.perform(key, payment);
        }
        if (answer instanceof BankAnswer.Known known) {
            finisher.finish(paymentId, key, known, Cause.RECOVERY);
            return true;
        }
        return false;
    }
}
