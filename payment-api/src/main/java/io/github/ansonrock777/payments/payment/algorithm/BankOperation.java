package io.github.ansonrock777.payments.payment.algorithm;

import static io.github.ansonrock777.payments.payment.algorithm.PaymentState.*;

import java.util.Optional;

/**
 * The four things we ask the bank for, and the states around each one. For example a capture starts from
 * AUTHORISED, waits in CAPTURING, and ends in CAPTURED (approved) or FAILED (refused).
 */
public enum BankOperation {
    AUTHORISE(CREATED, AUTHORISING, AUTHORISED, FAILED),
    CAPTURE(AUTHORISED, CAPTURING, CAPTURED, FAILED),
    REFUND(CAPTURED, REFUNDING, REFUNDED, CAPTURED),
    VOID(AUTHORISED, VOIDING, VOIDED, AUTHORISED);

    private final PaymentState from;
    private final PaymentState waiting;
    private final PaymentState approved;
    private final PaymentState refused;

    BankOperation(PaymentState from, PaymentState waiting, PaymentState approved, PaymentState refused) {
        this.from = from;
        this.waiting = waiting;
        this.approved = approved;
        this.refused = refused;
    }

    public PaymentState from() {
        return from;
    }

    public PaymentState waiting() {
        return waiting;
    }

    public PaymentState after(boolean isApproved) {
        return isApproved ? approved : refused;
    }

    /** A refused refund or cancel may be tried again, so its tries are numbered. The others happen once. */
    public boolean hasAttempts() {
        return this == REFUND || this == VOID;
    }

    /** The operation a payment in this state is waiting for, if any. */
    public static Optional<BankOperation> waitingIn(PaymentState state) {
        for (BankOperation op : values()) {
            if (op.waiting == state) {
                return Optional.of(op);
            }
        }
        return Optional.empty();
    }
}
