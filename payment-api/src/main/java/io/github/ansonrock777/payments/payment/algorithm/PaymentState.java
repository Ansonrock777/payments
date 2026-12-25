package io.github.ansonrock777.payments.payment.algorithm;

import java.util.EnumMap;
import java.util.EnumSet;
import java.util.Map;
import java.util.Set;

/**
 * The payment state machine: which state may follow which. Anything not in the table is refused.
 *
 * <p>A state that ends in -ING means "I asked the bank and do not know the answer yet". It is not a
 * failure, and only the bank's answer may end it.
 */
public enum PaymentState {
    CREATED,
    AUTHORISING,
    AUTHORISED,
    CAPTURING,
    CAPTURED,
    REFUNDING,
    REFUNDED,
    VOIDING,
    VOIDED,
    FAILED;

    private static final Map<PaymentState, Set<PaymentState>> NEXT = new EnumMap<>(Map.of(
            CREATED, EnumSet.of(AUTHORISING),
            AUTHORISING, EnumSet.of(AUTHORISED, FAILED),
            AUTHORISED, EnumSet.of(CAPTURING, VOIDING),
            CAPTURING, EnumSet.of(CAPTURED, FAILED),
            CAPTURED, EnumSet.of(REFUNDING),
            // Back to CAPTURED if the bank refuses the refund: the shop still has the money.
            REFUNDING, EnumSet.of(REFUNDED, CAPTURED),
            // Back to AUTHORISED if the bank refuses the cancel: the hold is still there.
            VOIDING, EnumSet.of(VOIDED, AUTHORISED)));

    /** O(1): one look in the table. */
    public boolean canMoveTo(PaymentState to) {
        return NEXT.getOrDefault(this, Set.of()).contains(to);
    }

    /** We asked the bank and do not know the answer yet. */
    public boolean isWaitingForBank() {
        return this == AUTHORISING || this == CAPTURING || this == REFUNDING || this == VOIDING;
    }
}
