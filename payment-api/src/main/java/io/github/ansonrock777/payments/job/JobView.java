package io.github.ansonrock777.payments.job;

import java.time.Instant;

/**
 * What staff see of a job. Its data stays inside.
 *
 * @param maxAttempts 0 means never give up
 */
public record JobView(
        long id,
        JobType type,
        String paymentId,
        String paymentReference,
        String status,
        int attempts,
        int maxAttempts,
        Instant runAt,
        String lastError,
        Instant createdAt,
        Instant finishedAt) {}
