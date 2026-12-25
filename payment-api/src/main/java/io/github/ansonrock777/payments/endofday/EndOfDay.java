package io.github.ansonrock777.payments.endofday;

import io.github.ansonrock777.payments.audit.AuditLog;
import io.github.ansonrock777.payments.common.ApiProblem;
import io.github.ansonrock777.payments.endofday.BankDays.BankDay;
import io.github.ansonrock777.payments.job.Job;
import io.github.ansonrock777.payments.job.JobRepository;
import io.github.ansonrock777.payments.job.JobType;
import io.github.ansonrock777.payments.job.NewJob;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.json.JsonMapper;

/** After each day in India: get the bank's file, upload it to the ledger, let the ledger compare. */
@Service
class EndOfDay {

    static final ZoneId INDIA = ZoneId.of("Asia/Kolkata");

    private record Data(LocalDate day) {}

    private final JobRepository jobs;
    private final BankDays days;
    private final AuditLog audit;
    private final Clock clock;
    private final JsonMapper json;

    EndOfDay(JobRepository jobs, BankDays days, AuditLog audit, Clock clock, JsonMapper json) {
        this.jobs = jobs;
        this.days = days;
        this.audit = audit;
        this.clock = clock;
        this.json = json;
    }

    /** Every hour, not once a day: if the app is off at midnight, the next hour makes up for it. */
    @Scheduled(cron = "${payments.end-of-day.cron}", zone = "Asia/Kolkata")
    @Transactional
    void yesterday() {
        add(today().minusDays(1));
    }

    /** For a day that was missed. Asking twice changes nothing. */
    @Transactional
    BankDay start(String staff, LocalDate day) {
        if (!day.isBefore(today())) {
            throw ApiProblem.conflict("This day is not over yet in India.");
        }
        add(day);
        audit.record(staff, "START_END_OF_DAY", "bank_day", day.toEpochDay());
        return days.get(day);
    }

    private void add(LocalDate day) {
        days.add(day);
        String fetch = "day:" + day + ":fetch";
        String upload = "day:" + day + ":upload";
        String reconcile = "day:" + day + ":reconcile";
        Instant now = clock.instant();
        String data = json.writeValueAsString(new Data(day));
        jobs.addAll(List.of(
                new NewJob(JobType.FETCH_STATEMENT, null, fetch, now, data, List.of()),
                new NewJob(JobType.UPLOAD_STATEMENT, null, upload, now, data, List.of(fetch)),
                new NewJob(JobType.RECONCILE, null, reconcile, now, data, List.of(upload))));
    }

    LocalDate dayOf(Job job) {
        return json.readValue(job.data(), Data.class).day();
    }

    private LocalDate today() {
        return LocalDate.ofInstant(clock.instant(), INDIA);
    }
}
