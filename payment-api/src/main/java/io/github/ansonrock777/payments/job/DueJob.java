package io.github.ansonrock777.payments.job;

import java.time.Instant;
import java.util.Comparator;

/** This job can run from {@code at} on. */
record DueJob(Instant at, long id) {

    /** Two jobs for the same instant: the older one first, so the order is never random. */
    static final Comparator<DueJob> ORDER = Comparator.comparing(DueJob::at).thenComparingLong(DueJob::id);
}
