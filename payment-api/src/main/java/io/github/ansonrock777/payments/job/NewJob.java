package io.github.ansonrock777.payments.job;

import java.time.Instant;
import java.util.List;

/**
 * @param key the same work is only ever stored once under one key
 * @param after keys of the jobs that must be done first: from the same call, or already stored
 */
public record NewJob(JobType type, Long paymentId, String key, Instant runAt, String data, List<String> after) {}
