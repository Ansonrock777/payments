package io.github.ansonrock777.payments.payment;

import io.github.ansonrock777.payments.bank.BankAnswer;
import io.github.ansonrock777.payments.common.CrashPoints;
import io.github.ansonrock777.payments.idempotency.IdempotencyKeys;
import io.github.ansonrock777.payments.payment.algorithm.BankKey;
import io.github.ansonrock777.payments.payment.algorithm.BankOperation;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.json.JsonMapper;

/**
 * The one way to finish an operation. The bank's reply, its later message and our recovery can all learn
 * the same result, perhaps at the same moment. All of them come here, and the guarded update lets one win.
 */
@Service
public class PaymentFinisher {

    private final PaymentRepository payments;
    private final IdempotencyKeys keys;
    private final PaymentJobs jobs;
    private final JsonMapper json;
    private final CrashPoints crash;

    PaymentFinisher(
            PaymentRepository payments, IdempotencyKeys keys, PaymentJobs jobs, JsonMapper json, CrashPoints crash) {
        this.payments = payments;
        this.keys = keys;
        this.jobs = jobs;
        this.json = json;
        this.crash = crash;
    }

    /**
     * The result is matched on the operation and its attempt, never on the state it would lead to. If it
     * were, a late "capture succeeded" could end a refund that is still running, because REFUNDING may
     * legally go back to CAPTURED.
     *
     * @return true if this call finished it, false if it was finished already or the news is out of date
     */
    @Transactional
    public boolean finish(long paymentId, BankKey key, BankAnswer.Known answer, Cause cause) {
        BankOperation operation = key.operation();
        // Locks the row, so the attempt cannot change between this check and the update.
        Payment before = payments.lock(paymentId);
        if (before.attempt(operation) != key.attempt()
                || !payments.move(paymentId, operation.waiting(), operation.after(answer.approved()), cause)) {
            return false;
        }
        payments.saveAnswer(paymentId, operation, answer);
        // Without this, a payment that recovery finished would leave its key "in progress" for ever.
        Payment after = payments.get(paymentId);
        keys.complete(paymentId, operation, key.attempt(), json.writeValueAsString(PaymentView.of(after)));
        jobs.afterFinish(after, operation, answer.approved());
        crash.reached("before-second-commit", operation);
        return true;
    }
}
