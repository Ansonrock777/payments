package io.github.ansonrock777.payments.payment;

import io.github.ansonrock777.payments.payment.PaymentAdmin.PaymentDetail;
import io.github.ansonrock777.payments.payment.PaymentAdmin.PaymentPage;
import io.github.ansonrock777.payments.payment.algorithm.PaymentState;
import java.util.Set;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** For the console. Staff only (SecurityConfig). */
@RestController
class PaymentAdminController {

    private final PaymentAdmin payments;

    PaymentAdminController(PaymentAdmin payments) {
        this.payments = payments;
    }

    @GetMapping("/admin/payments")
    PaymentPage list(
            @RequestParam(defaultValue = "") Set<PaymentState> state, @RequestParam(required = false) String before) {
        return payments.list(state, before);
    }

    @GetMapping("/admin/payments/{id}")
    PaymentDetail get(@PathVariable String id) {
        return payments.find(id);
    }
}
