package io.github.ansonrock777.payments.payment;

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
        Instant updatedAt) {}
