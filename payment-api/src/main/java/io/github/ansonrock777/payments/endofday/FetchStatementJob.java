package io.github.ansonrock777.payments.endofday;

import io.github.ansonrock777.payments.bank.BankClient;
import io.github.ansonrock777.payments.job.Job;
import io.github.ansonrock777.payments.job.JobHandler;
import io.github.ansonrock777.payments.job.JobType;
import org.springframework.stereotype.Component;

/** Step 1: get the bank's file for the day. */
@Component
class FetchStatementJob implements JobHandler {

    private static final int MAX_LENGTH = 1024 * 1024;

    private final BankClient bank;
    private final EndOfDay endOfDay;
    private final BankDays days;

    FetchStatementJob(BankClient bank, EndOfDay endOfDay, BankDays days) {
        this.bank = bank;
        this.endOfDay = endOfDay;
        this.days = days;
    }

    @Override
    public JobType type() {
        return JobType.FETCH_STATEMENT;
    }

    @Override
    public Outcome run(Job job) {
        var day = endOfDay.dayOf(job);
        String file = bank.statement(day).orElse(null);
        if (file == null) {
            return new Retry("The bank did not send its file.");
        }
        if (file.length() > MAX_LENGTH) {
            return new Dead("The bank's file is bigger than 1 MB. The ledger does not take it.");
        }
        days.saveFile(day, file);
        return new Done();
    }
}
