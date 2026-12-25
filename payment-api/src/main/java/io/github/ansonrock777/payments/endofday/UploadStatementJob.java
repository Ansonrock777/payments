package io.github.ansonrock777.payments.endofday;

import io.github.ansonrock777.payments.job.Job;
import io.github.ansonrock777.payments.job.JobHandler;
import io.github.ansonrock777.payments.job.JobType;
import io.github.ansonrock777.payments.ledger.LedgerClient;
import io.github.ansonrock777.payments.ledger.LedgerClient.KeyConflict;
import io.github.ansonrock777.payments.ledger.LedgerClient.Refused;
import io.github.ansonrock777.payments.ledger.LedgerClient.TryLater;
import io.github.ansonrock777.payments.ledger.LedgerClient.Written;
import org.springframework.stereotype.Component;
import tools.jackson.databind.json.JsonMapper;

/** Step 2: give the file to the ledger, and keep the number it gets there. */
@Component
class UploadStatementJob implements JobHandler {

    private final LedgerClient ledger;
    private final EndOfDay endOfDay;
    private final BankDays days;
    private final JsonMapper json;

    UploadStatementJob(LedgerClient ledger, EndOfDay endOfDay, BankDays days, JsonMapper json) {
        this.ledger = ledger;
        this.endOfDay = endOfDay;
        this.days = days;
        this.json = json;
    }

    @Override
    public JobType type() {
        return JobType.UPLOAD_STATEMENT;
    }

    @Override
    public Outcome run(Job job) {
        var day = endOfDay.dayOf(job);
        String file = days.file(day);
        if (file.lines().count() < 2) {
            return new Done(); // only the header: no money moved, and the ledger refuses an empty file
        }
        return switch (ledger.upload("bank-" + day + ".csv", file)) {
            case Written(String body) -> {
                days.saveStatementId(day, json.readTree(body).get("id").asLong());
                yield new Done();
            }
            case TryLater(var reason, var atLeast) -> new Retry(reason, atLeast);
            // We died after the upload, before the number was saved. The ledger does not tell it again.
            case KeyConflict c ->
                new Dead("The ledger already has this file, but its number was lost. Reconcile it in the ledger.");
            case Refused(var reason) -> new Dead(reason);
        };
    }
}
