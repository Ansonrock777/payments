package io.github.ansonrock777.payments.job;

import java.util.UUID;

/**
 * A job that this worker has claimed.
 *
 * @param paymentId null for jobs that are not about one payment
 * @param leaseToken proves that the job is still ours when we write down the result
 */
public record Job(long id, JobType type, Long paymentId, String data, int attempts, UUID leaseToken) {}
