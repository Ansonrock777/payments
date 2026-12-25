package io.github.ansonrock777.payments.job;

import io.github.ansonrock777.payments.job.algorithm.Backoff;
import java.time.Duration;

/**
 * What kinds of work there are, and how patient we are with each. A shop that is gone for good must not be
 * called for ever. But "the ledger is off" always ends, and giving up would lose an entry (ADR-0003).
 */
public enum JobType {
    /** Ask the bank about a payment that is still waiting. */
    CHECK_BANK(0, Duration.ofSeconds(60)),
    LEDGER_CAPTURE(0, Duration.ofSeconds(60)),
    LEDGER_REFUND(0, Duration.ofSeconds(60)),
    /** Tell the shop. */
    WEBHOOK(8, Duration.ofSeconds(64)),
    /** The ledger refused a capture for good, so the customer gets the money back. */
    SAGA_REFUND(20, Duration.ofMinutes(10)),
    /** Let go of money that was held but never captured. */
    EXPIRE_HOLD(20, Duration.ofMinutes(10)),
    /** The end of the day, in three steps. */
    FETCH_STATEMENT(0, Duration.ofMinutes(10)),
    UPLOAD_STATEMENT(0, Duration.ofMinutes(10)),
    RECONCILE(0, Duration.ofMinutes(10));

    private final int maxAttempts;
    private final Backoff backoff;

    /** @param maxAttempts 0 means never give up */
    JobType(int maxAttempts, Duration cap) {
        this.maxAttempts = maxAttempts;
        this.backoff = new Backoff(Duration.ofSeconds(1), cap);
    }

    /** 0 means never give up. */
    public int maxAttempts() {
        return maxAttempts;
    }

    public boolean givesUpAfter(int attempts) {
        return maxAttempts > 0 && attempts >= maxAttempts;
    }

    public Backoff backoff() {
        return backoff;
    }
}
