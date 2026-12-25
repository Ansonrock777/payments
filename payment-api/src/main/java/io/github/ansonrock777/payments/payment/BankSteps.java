package io.github.ansonrock777.payments.payment;

import io.github.ansonrock777.payments.bank.BankAnswer;
import io.github.ansonrock777.payments.bank.BankClient;
import io.github.ansonrock777.payments.common.CrashPoints;
import io.github.ansonrock777.payments.job.JobHandler.Done;
import io.github.ansonrock777.payments.job.JobHandler.Outcome;
import io.github.ansonrock777.payments.job.JobHandler.Retry;
import io.github.ansonrock777.payments.payment.algorithm.BankOperation;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

/** The two halves of every operation: note what we are about to do, then ask the bank. */
@Service
public class BankSteps {

    private final PaymentRepository payments;
    private final PaymentJobs jobs;
    private final PaymentFinisher finisher;
    private final BankClient bank;
    private final TransactionTemplate tx;
    private final CrashPoints crash;

    BankSteps(
            PaymentRepository payments,
            PaymentJobs jobs,
            PaymentFinisher finisher,
            BankClient bank,
            TransactionTemplate tx,
            CrashPoints crash) {
        this.payments = payments;
        this.jobs = jobs;
        this.finisher = finisher;
        this.bank = bank;
        this.tx = tx;
        this.crash = crash;
    }

    /** Inside the caller's transaction. False if the payment is not in the right state. */
    boolean start(long paymentId, BankOperation operation, Cause cause) {
        if (!payments.start(paymentId, operation, cause)) {
            return false;
        }
        jobs.afterStart(payments.get(paymentId), operation);
        return true;
    }

    /** Outside any transaction. A timeout is not a failure, so then nothing is written down. */
    void askBank(Payment payment, BankOperation operation, Cause cause) {
        var key = payment.bankKey(operation);
        crash.reached("before-bank", operation);
        BankAnswer answer = bank.perform(key, payment);
        crash.reached("after-bank", operation);
        if (answer instanceof BankAnswer.Known known) {
            finisher.finish(payment.id(), key, known, cause);
        }
    }

    /** For jobs that give money back: refund or let go, until it has really happened. */
    Outcome undo(long paymentId, BankOperation operation, Cause cause) {
        if (tx.execute(s -> start(paymentId, operation, cause))) {
            askBank(payments.get(paymentId), operation, cause);
        }
        Payment now = payments.get(paymentId);
        if (now.state() == operation.from()) {
            return new Retry("The bank refused: " + now.failureReason());
        }
        if (now.state() == operation.waiting()) {
            return new Retry("The bank has not answered yet.");
        }
        return new Done(); // it happened, or somebody else moved the payment on
    }
}
