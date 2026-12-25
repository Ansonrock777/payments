package io.github.ansonrock777.payments.payment;

import io.github.ansonrock777.payments.common.ApiProblem;
import io.github.ansonrock777.payments.merchant.Merchant;
import io.github.ansonrock777.payments.payment.PaymentService.Reply;
import io.github.ansonrock777.payments.payment.algorithm.BankOperation;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import java.net.URI;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RestController;

@RestController
class PaymentController {

    private static final String IDEMPOTENCY_KEY = "Idempotency-Key";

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

    private final PaymentService payments;

    PaymentController(PaymentService payments) {
        this.payments = payments;
    }

    @PostMapping("/payments")
    ResponseEntity<String> create(
            @AuthenticationPrincipal Merchant shop,
            @RequestHeader(IDEMPOTENCY_KEY) String key,
            @Valid @RequestBody CreatePayment request) {
        Reply reply = payments.create(
                shop.id(), checked(key), request.amountPaise(), request.customerToken(), request.reference());
        return respond(reply, HttpStatus.CREATED);
    }

    @PostMapping("/payments/{id}/capture")
    ResponseEntity<String> capture(
            @AuthenticationPrincipal Merchant shop,
            @RequestHeader(IDEMPOTENCY_KEY) String key,
            @PathVariable String id) {
        return respond(payments.act(shop.id(), checked(key), BankOperation.CAPTURE, id), HttpStatus.OK);
    }

    @PostMapping("/payments/{id}/refund")
    ResponseEntity<String> refund(
            @AuthenticationPrincipal Merchant shop,
            @RequestHeader(IDEMPOTENCY_KEY) String key,
            @PathVariable String id) {
        return respond(payments.act(shop.id(), checked(key), BankOperation.REFUND, id), HttpStatus.OK);
    }

    /** Lets go of an approved payment that was never captured. */
    @PostMapping("/payments/{id}/cancel")
    ResponseEntity<String> cancel(
            @AuthenticationPrincipal Merchant shop,
            @RequestHeader(IDEMPOTENCY_KEY) String key,
            @PathVariable String id) {
        return respond(payments.act(shop.id(), checked(key), BankOperation.VOID, id), HttpStatus.OK);
    }

    @GetMapping("/payments/{id}")
    PaymentView get(@AuthenticationPrincipal Merchant shop, @PathVariable String id) {
        return PaymentView.of(payments.find(shop.id(), id));
    }

    private static String checked(String key) {
        if (key.isBlank() || key.length() > 255 || key.chars().anyMatch(Character::isISOControl)) {
            throw ApiProblem.badRequest("Idempotency-Key must be 1 to 255 visible characters.");
        }
        return key;
    }

    /** 202 means "we asked the bank and it has not answered yet": ask again later, nothing has failed. */
    private static ResponseEntity<String> respond(Reply reply, HttpStatus fresh) {
        HttpStatus status = reply.waiting() ? HttpStatus.ACCEPTED : reply.replayed() ? HttpStatus.OK : fresh;
        var response = ResponseEntity.status(status).contentType(MediaType.APPLICATION_JSON);
        if (fresh == HttpStatus.CREATED) {
            response.location(URI.create("/payments/" + reply.paymentId()));
        }
        if (reply.replayed()) {
            response.header("Idempotent-Replayed", "true");
        }
        return response.body(reply.body());
    }
}
