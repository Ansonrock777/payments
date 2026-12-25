package io.github.ansonrock777.payments.payment;

import io.github.ansonrock777.payments.bank.BankAnswer;
import io.github.ansonrock777.payments.bank.BankClient;
import io.github.ansonrock777.payments.common.ApiProblem;
import io.github.ansonrock777.payments.common.Crypto;
import io.github.ansonrock777.payments.idempotency.IdempotencyKeys;
import io.github.ansonrock777.payments.idempotency.IdempotencyKeys.Seen;
import io.github.ansonrock777.payments.payment.algorithm.BankKey;
import io.github.ansonrock777.payments.payment.algorithm.BankOperation;
import java.util.function.Supplier;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.databind.json.JsonMapper;

/**
 * One request from a shop, in five steps: transaction 1, the bank, transaction 2, reply.
 *
 * <p>Why not one big transaction? A rollback cannot un-charge the bank, and waiting for the network would
 * hold locks. So the first transaction writes down what we are about to do, and the second writes down how
 * it went. If we die in between, the first note is how recovery knows that something needs finishing.
 */
@Service
public class PaymentService {

    /** The reply for the shop. {@code waiting} means the bank has not answered yet. */
    public record Reply(String paymentId, String body, boolean waiting, boolean replayed) {}

    /** What transaction 1 found: a new request to carry out, or one we have answered before. */
    private record Started(Payment payment, Reply replay) {}

    private final PaymentRepository payments;
    private final PaymentFinisher finisher;
    private final IdempotencyKeys keys;
    private final BankClient bank;
    private final TransactionTemplate tx;
    private final JsonMapper json;

    PaymentService(
            PaymentRepository payments,
            PaymentFinisher finisher,
            IdempotencyKeys keys,
            BankClient bank,
            TransactionTemplate tx,
            JsonMapper json) {
        this.payments = payments;
        this.finisher = finisher;
        this.keys = keys;
        this.bank = bank;
        this.tx = tx;
        this.json = json;
    }

    public Reply create(long merchantId, String key, long amountPaise, String customerToken, String reference) {
        // The reference comes last because it is the only part that may contain the separator.
        String hash = hash(BankOperation.AUTHORISE, amountPaise + "|" + customerToken + "|" + reference);
        return carryOut(merchantId, key, BankOperation.AUTHORISE, hash, () -> {
            Payment payment = payments.create(merchantId, amountPaise, customerToken, reference);
            payments.start(payment.id(), BankOperation.AUTHORISE, Cause.API);
            return payment.id();
        });
    }

    /** Capture, refund or cancel. */
    public Reply act(long merchantId, String key, BankOperation operation, String publicId) {
        return carryOut(merchantId, key, operation, hash(operation, publicId), () -> {
            Payment payment = find(merchantId, publicId);
            if (!payments.start(payment.id(), operation, Cause.API)) {
                // Thrown inside transaction 1, so the key is rolled back too and stays unused.
                throw ApiProblem.conflict("The payment is %s, so this is not possible now."
                        .formatted(payments.get(payment.id()).state()));
            }
            return payment.id();
        });
    }

    /** Another shop's payment gives the same 404 as one that does not exist, so IDs do not leak. */
    public Payment find(long merchantId, String publicId) {
        return payments.find(merchantId, publicId).orElseThrow(() -> ApiProblem.notFound("There is no such payment."));
    }

    private Reply carryOut(
            long merchantId, String key, BankOperation operation, String hash, Supplier<Long> startPayment) {
        // Transaction 1: remember the key and move the payment to its waiting state.
        Started started = tx.execute(status -> {
            if (!keys.insert(merchantId, key, operation, hash)) {
                return new Started(null, replay(keys.find(merchantId, key), hash));
            }
            Payment payment = payments.get(startPayment.get());
            keys.attach(merchantId, key, payment.id(), payment.attempt(operation));
            return new Started(payment, null);
        });
        if (started.replay() != null) {
            return started.replay();
        }
        Payment payment = started.payment();

        // No transaction is open here. BankClient refuses to run inside one.
        BankKey bankKey = payment.bankKey(operation);
        BankAnswer answer = bank.perform(bankKey, payment);

        // Transaction 2: write down how it went. A timeout is not a failure, so then nothing is written.
        if (answer instanceof BankAnswer.Known known) {
            finisher.finish(payment.id(), bankKey, known, Cause.API);
        }
        return replyFrom(merchantId, key);
    }

    /** Reads the reply from the key, because recovery or the bank's message may have finished it before us. */
    private Reply replyFrom(long merchantId, String key) {
        return tx.execute(status -> {
            Seen seen = keys.find(merchantId, key);
            Payment payment = payments.get(seen.paymentId());
            return seen.isDone()
                    ? new Reply(payment.publicId(), seen.responseBody(), false, false)
                    : new Reply(payment.publicId(), json.writeValueAsString(PaymentView.of(payment)), true, false);
        });
    }

    private Reply replay(Seen seen, String hash) {
        if (!seen.requestHash().equals(hash)) {
            throw ApiProblem.conflict("This Idempotency-Key was already used for a different request.");
        }
        if (!seen.isDone()) {
            throw ApiProblem.stillRunning("The first request with this Idempotency-Key is not finished yet.");
        }
        return new Reply(payments.get(seen.paymentId()).publicId(), seen.responseBody(), false, true);
    }

    /** Made from the values we read, not from the raw text, so spaces and field order do not matter. */
    private static String hash(BankOperation operation, String details) {
        return Crypto.sha256Hex(operation + "|" + details);
    }
}
