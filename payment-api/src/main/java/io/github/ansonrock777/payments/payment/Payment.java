package io.github.ansonrock777.payments.payment;

import io.github.ansonrock777.payments.payment.algorithm.BankKey;
import io.github.ansonrock777.payments.payment.algorithm.BankOperation;
import io.github.ansonrock777.payments.payment.algorithm.PaymentState;
import java.time.Instant;

public record Payment(
        long id,
        String publicId,
        long merchantId,
        long amountPaise,
        String customerToken,
        String reference,
        PaymentState state,
        String bankPaymentId,
        String captureReference,
        String refundReference,
        int refundAttempt,
        int voidAttempt,
        String failureReason,
        Instant createdAt,
        Instant updatedAt) {

    /** Which try of this operation is the current one. */
    public int attempt(BankOperation operation) {
        return switch (operation) {
            case REFUND -> refundAttempt;
            case VOID -> voidAttempt;
            case AUTHORISE, CAPTURE -> 0;
        };
    }

    public BankKey bankKey(BankOperation operation) {
        return new BankKey(publicId, operation, attempt(operation));
    }
}
