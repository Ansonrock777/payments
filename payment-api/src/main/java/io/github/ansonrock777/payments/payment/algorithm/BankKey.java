package io.github.ansonrock777.payments.payment.algorithm;

import java.util.Locale;

/**
 * The key we send to the bank: {@code pay_x:capture} or {@code pay_x:refund:2}. It is worked out from the
 * payment and never random, so after a crash we build the same key again and the bank recognises it.
 * A second refund try gets a new number: with the old key the bank would only repeat its refusal.
 */
public record BankKey(String paymentId, BankOperation operation, int attempt) {

    @Override
    public String toString() {
        String key = paymentId + ":" + operation.name().toLowerCase(Locale.ROOT);
        return operation.hasAttempts() ? key + ":" + attempt : key;
    }
}
