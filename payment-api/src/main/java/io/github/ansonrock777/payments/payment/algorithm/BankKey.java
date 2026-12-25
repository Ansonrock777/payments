package io.github.ansonrock777.payments.payment.algorithm;

import java.util.Locale;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * The key we send to the bank: {@code pay_x:capture} or {@code pay_x:refund:2}. It is worked out from the
 * payment and never random, so after a crash we build the same key again and the bank recognises it.
 * A second refund try gets a new number: with the old key the bank would only repeat its refusal.
 */
public record BankKey(String paymentId, BankOperation operation, int attempt) {

    private static final Pattern FORM =
            Pattern.compile("([^:]{1,100}):(authorise|capture|refund|void)(?::(\\d{1,9}))?");

    /** The way back from the text. Empty if it was not made by {@link #toString}. */
    public static Optional<BankKey> parse(String text) {
        Matcher m = FORM.matcher(text);
        if (!m.matches()) {
            return Optional.empty();
        }
        var key = new BankKey(
                m.group(1),
                BankOperation.valueOf(m.group(2).toUpperCase(Locale.ROOT)),
                m.group(3) == null ? 0 : Integer.parseInt(m.group(3)));
        return key.toString().equals(text) ? Optional.of(key) : Optional.empty();
    }

    @Override
    public String toString() {
        String key = paymentId + ":" + operation.name().toLowerCase(Locale.ROOT);
        return operation.hasAttempts() ? key + ":" + attempt : key;
    }
}
