package io.github.ansonrock777.payments.payment;

import io.github.ansonrock777.payments.job.Job;
import io.github.ansonrock777.payments.job.JobHandler;
import io.github.ansonrock777.payments.job.JobType;
import io.github.ansonrock777.payments.payment.algorithm.BankOperation;
import org.springframework.stereotype.Component;

/** Undoes a capture that the ledger will never accept (saga). */
@Component
class SagaRefundJob implements JobHandler {

    private final BankSteps steps;

    SagaRefundJob(BankSteps steps) {
        this.steps = steps;
    }

    @Override
    public JobType type() {
        return JobType.SAGA_REFUND;
    }

    @Override
    public Outcome run(Job job) {
        return steps.undo(job.paymentId(), BankOperation.REFUND, Cause.SAGA);
    }
}
