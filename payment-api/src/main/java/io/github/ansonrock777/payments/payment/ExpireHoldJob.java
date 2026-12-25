package io.github.ansonrock777.payments.payment;

import io.github.ansonrock777.payments.job.Job;
import io.github.ansonrock777.payments.job.JobHandler;
import io.github.ansonrock777.payments.job.JobType;
import io.github.ansonrock777.payments.payment.algorithm.BankOperation;
import org.springframework.stereotype.Component;

/** Runs once per approved payment, days later. Usually it was captured long ago and nothing happens. */
@Component
class ExpireHoldJob implements JobHandler {

    private final BankSteps steps;

    ExpireHoldJob(BankSteps steps) {
        this.steps = steps;
    }

    @Override
    public JobType type() {
        return JobType.EXPIRE_HOLD;
    }

    @Override
    public Outcome run(Job job) {
        return steps.undo(job.paymentId(), BankOperation.VOID, Cause.EXPIRY);
    }
}
