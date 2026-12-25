package io.github.ansonrock777.payments.job;

import java.time.Instant;

/** What staff see of a job. Its data stays inside. */
public record JobView(
        long id,
        JobType type,
        String paymentId,
        String status,
        int attempts,
        Instant runAt,
        String lastError,
        Instant createdAt,
        Instant finishedAt) {}
