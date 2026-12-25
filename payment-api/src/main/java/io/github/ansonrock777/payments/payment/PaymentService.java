package io.github.ansonrock777.payments.payment;

import io.github.ansonrock777.payments.common.ApiProblem;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class PaymentService {

    private final PaymentRepository payments;

    PaymentService(PaymentRepository payments) {
        this.payments = payments;
    }

    @Transactional
    public Payment create(long merchantId, long amountPaise, String customerToken, String reference) {
        return payments.create(merchantId, amountPaise, customerToken, reference);
    }

    /** Another shop's payment gives the same 404 as one that does not exist, so IDs do not leak. */
    public Payment find(long merchantId, String publicId) {
        return payments.find(merchantId, publicId).orElseThrow(() -> ApiProblem.notFound("There is no such payment."));
    }
}
