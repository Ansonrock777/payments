package io.github.ansonrock777.payments.payment;

import io.github.ansonrock777.payments.merchant.Merchant;
import io.github.ansonrock777.payments.payment.algorithm.PaymentState;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import java.net.URI;
import java.time.Instant;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

@RestController
class PaymentController {

    /** ₹10 crore. Far above any real order here, and far below where adding amounts could overflow. */
    static final long MAX_PAISE = 10_000_000_000L;

    record CreatePayment(
            @NotNull @Positive @Max(MAX_PAISE) Long amountPaise,

            // Letters and underscores only, so a card number can never be stored by mistake. The
            // message does not repeat the value.
            @NotNull
            @Size(max = 64)
            @Pattern(regexp = "tok_[a-z_]+", message = "must be a token such as tok_ok, never a card number")
            String customerToken,

            @NotBlank @Size(max = 140) @Pattern(regexp = "\\P{Cntrl}*", message = "must not contain control characters")
            String reference) {}

    /** What a shop sees. Internal IDs and bank references stay inside. */
    record PaymentView(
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

    private final PaymentService payments;

    PaymentController(PaymentService payments) {
        this.payments = payments;
    }

    @PostMapping("/payments")
    ResponseEntity<PaymentView> create(
            @AuthenticationPrincipal Merchant shop, @Valid @RequestBody CreatePayment request) {
        Payment payment =
                payments.create(shop.id(), request.amountPaise(), request.customerToken(), request.reference());
        return ResponseEntity.created(URI.create("/payments/" + payment.publicId()))
                .body(PaymentView.of(payment));
    }

    @GetMapping("/payments/{id}")
    PaymentView get(@AuthenticationPrincipal Merchant shop, @PathVariable String id) {
        return PaymentView.of(payments.find(shop.id(), id));
    }
}
