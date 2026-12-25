package io.github.ansonrock777.payments.ratelimit.algorithm;

/** Decides if one more request may go through right now. */
public interface RateLimiter {

    /** @return 0 if the request may go through, otherwise how many nanoseconds to wait before asking again */
    long tryTake();
}
