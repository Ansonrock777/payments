package io.github.ansonrock777.payments.payment;

import io.github.ansonrock777.payments.bank.BankAnswer;
import io.github.ansonrock777.payments.bank.BankClient;
import io.github.ansonrock777.payments.payment.algorithm.BankKey;
import io.github.ansonrock777.payments.payment.algorithm.BankOperation;
import java.time.Duration;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** Finds payments that never heard back from the bank, and asks. */
@Component
public class PaymentRecovery {

    private static final Logger log = LoggerFactory.getLogger(PaymentRecovery.class);

    private final PaymentRepository payments;
    private final PaymentFinisher finisher;
    private final BankClient bank;
    private final Duration stuckAfter;

    PaymentRecovery(
            PaymentRepository payments,
            PaymentFinisher finisher,
            BankClient bank,
            @Value("${payments.recovery.stuck-after}") Duration stuckAfter) {
        this.payments = payments;
        this.finisher = finisher;
        this.bank = bank;
        this.stuckAfter = stuckAfter;
    }

    // shortcut: a plain timer that asks about every waiting payment each time; becomes a job in M3.2
    @Scheduled(initialDelayString = "${payments.recovery.every}", fixedDelayString = "${payments.recovery.every}")
    public void recoverStuck() {
        for (Payment payment : payments.findWaiting(stuckAfter)) {
            try {
                recover(payment.id());
            } catch (RuntimeException e) {
                log.error("Could not recover payment {}", payment.publicId(), e); // the others still get their turn
            }
        }
    }

    /** @return true if the payment is not waiting any more */
    public boolean recover(long paymentId) {
        Payment payment = payments.get(paymentId);
        BankOperation operation = BankOperation.waitingIn(payment.state()).orElse(null);
        if (operation == null) {
            return true;
        }
        BankKey key = payment.bankKey(operation);
        BankAnswer answer = bank.status(key);
        if (answer instanceof BankAnswer.NeverSeen) {
            // The request got lost on the way. Send it again with the same key: if the first one turns up
            // after all, the bank sees the key twice and still does the work once.
            answer = bank.perform(key, payment);
        }
        if (answer instanceof BankAnswer.Known known) {
            finisher.finish(paymentId, key, known, Cause.RECOVERY);
            return true;
        }
        return false;
    }
}
