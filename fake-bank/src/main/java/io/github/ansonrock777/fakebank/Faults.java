package io.github.ansonrock777.fakebank;

import java.time.Duration;
import java.util.Locale;
import java.util.Map;
import java.util.Queue;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * The faults a test has ordered. Each belongs to one bank key and is used up by one call, so tests never
 * disturb each other and a retry of the same call then works.
 */
@Component
class Faults {

    private static final String TOKEN_PREFIX = "tok_fault_";

    private final Map<String, Queue<Fault>> planned = new ConcurrentHashMap<>();
    private final Map<String, CountDownLatch> holds = new ConcurrentHashMap<>();
    private final Map<String, Boolean> tokenFaultUsed = new ConcurrentHashMap<>();
    private final Duration hang;

    Faults(@Value("${bank.hang}") Duration hang) {
        this.hang = hang;
    }

    void plan(String bankKey, Fault fault) {
        planned.computeIfAbsent(bankKey, k -> new ConcurrentLinkedQueue<>()).add(fault);
    }

    /** The fault for this call, or null. A token such as {@code tok_fault_timeout} breaks the first try. */
    Fault next(String bankKey, String customerToken) {
        Queue<Fault> queue = planned.get(bankKey);
        Fault fault = queue == null ? null : queue.poll();
        if (fault == null
                && customerToken != null
                && customerToken.startsWith(TOKEN_PREFIX)
                && tokenFaultUsed.putIfAbsent(bankKey, true) == null) {
            fault = Fault.valueOf(customerToken.substring(TOKEN_PREFIX.length()).toUpperCase(Locale.ROOT));
        }
        return fault;
    }

    /** Says nothing until long after the caller has given up. */
    void hang() throws InterruptedException {
        Thread.sleep(hang);
    }

    void hold(String bankKey) throws InterruptedException {
        holds.computeIfAbsent(bankKey, k -> new CountDownLatch(1)).await(hang.toMillis(), TimeUnit.MILLISECONDS);
    }

    void release(String bankKey) {
        holds.computeIfAbsent(bankKey, k -> new CountDownLatch(1)).countDown();
    }
}
