package io.github.ansonrock777.payments.endofday;

import io.github.ansonrock777.payments.job.Job;
import io.github.ansonrock777.payments.job.JobHandler;
import io.github.ansonrock777.payments.job.JobRepository;
import io.github.ansonrock777.payments.job.JobType;
import io.github.ansonrock777.payments.ledger.LedgerClient;
import io.github.ansonrock777.payments.ledger.LedgerClient.KeyConflict;
import io.github.ansonrock777.payments.ledger.LedgerClient.Refused;
import io.github.ansonrock777.payments.ledger.LedgerClient.TryLater;
import io.github.ansonrock777.payments.ledger.LedgerClient.Written;
import java.util.Set;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import tools.jackson.databind.json.JsonMapper;

/** Step 3: the ledger compares its own entries with the bank's file. */
@Component
class ReconcileJob implements JobHandler {

    private static final Logger log = LoggerFactory.getLogger(ReconcileJob.class);

    private final LedgerClient ledger;
    private final EndOfDay endOfDay;
    private final BankDays days;
    private final JobRepository jobs;
    private final JsonMapper json;

    ReconcileJob(LedgerClient ledger, EndOfDay endOfDay, BankDays days, JobRepository jobs, JsonMapper json) {
        this.ledger = ledger;
        this.endOfDay = endOfDay;
        this.days = days;
        this.jobs = jobs;
        this.json = json;
    }

    @Override
    public JobType type() {
        return JobType.RECONCILE;
    }

    @Override
    public Outcome run(Job job) {
        var day = endOfDay.dayOf(job);
        Long statement = days.get(day).statementId();
        if (statement == null) {
            days.saveResult(day, 0, 0, 0); // a day without movements
            return new Done();
        }
        // An entry that is only late would look like one that is missing.
        var dayEnd = day.plusDays(1).atStartOfDay(EndOfDay.INDIA).toInstant();
        int open = jobs.countOpen(Set.of(JobType.CHECK_BANK, JobType.LEDGER_CAPTURE, JobType.LEDGER_REFUND), dayEnd);
        if (open > 0) {
            return new Retry(open + " payments of this day are not in the ledger yet.");
        }
        return switch (ledger.reconcile(statement)) {
            case Written(String body) -> {
                var run = json.readTree(body);
                int suggested = run.get("suggested").asInt();
                int breaks = run.get("breaks").asInt();
                days.saveResult(day, run.get("matched").asInt(), suggested, breaks);
                if (suggested + breaks > 0) {
                    log.warn("Day {}: {} suggestions and {} breaks to look at in the ledger", day, suggested, breaks);
                }
                yield new Done();
            }
            case TryLater(var reason, var atLeast) -> new Retry(reason, atLeast);
            case KeyConflict(var reason) -> new Dead(reason);
            case Refused(var reason) -> new Dead(reason);
        };
    }
}
