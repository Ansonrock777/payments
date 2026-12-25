package io.github.ansonrock777.payments.payment;

import io.github.ansonrock777.payments.payment.algorithm.PaymentState;
import java.time.Instant;

/** What a shop sees. Internal IDs and bank references stay inside. */
public record PaymentView(
        String id,
        long amountPaise,
        String reference,
        PaymentState state,
        String failureReason,
        Instant createdAt,
        Instant updatedAt) {

    static PaymentView of(Payment p) {
        return new PaymentView(
                p.publicId(),
                p.amountPaise(),
                p.reference(),
                p.state(),
                p.failureReason(),
                p.createdAt(),
                p.updatedAt());
    }
}
