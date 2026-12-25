package io.github.ansonrock777.fakebank;

import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ThreadLocalRandom;
import org.springframework.stereotype.Component;

/**
 * What the bank remembers. Like a real one it is idempotent: a key it has seen gets the first result
 * again. But a NEW key for the same payment charges the customer AGAIN. That is on purpose: it is how
 * a test can see that the payment service made a mistake.
 */
@Component
class Bank {

    enum Outcome {
        APPROVED,
        REFUSED
    }

    record Request(String paymentReference, long amountPaise, String customerToken, String bankPaymentId) {}

    record Result(
            String bankKey,
            Operation operation,
            Outcome outcome,
            String bankPaymentId,
            String reference,
            String reason) {}

    /** How often the money of one payment really moved. */
    record Counts(int authorised, int charged, int refunded, int voided) {

        Counts plus(Operation operation) {
            return switch (operation) {
                case AUTHORISE -> new Counts(authorised + 1, charged, refunded, voided);
                case CAPTURE -> new Counts(authorised, charged + 1, refunded, voided);
                case REFUND -> new Counts(authorised, charged, refunded + 1, voided);
                case VOID -> new Counts(authorised, charged, refunded, voided + 1);
            };
        }
    }

    private static final Counts NONE = new Counts(0, 0, 0, 0);

    private static final ZoneId INDIA = ZoneId.of("Asia/Kolkata");

    /** One line of the day's file. Plus is money from the customer, minus is money back. */
    private record Movement(LocalDate day, long amountPaise, String reference, String description) {}

    private final Clock clock;
    private final List<Movement> movements = new ArrayList<>();
    private final Map<String, Result> resultsByKey = new HashMap<>();
    private final Map<String, Counts> countsByPayment = new HashMap<>();

    Bank(Clock clock) {
        this.clock = clock;
    }

    /** One at a time, so two calls with the same key can never both do the work. */
    synchronized Result perform(Operation operation, String bankKey, Request request, boolean refuse) {
        Result earlier = resultsByKey.get(bankKey);
        if (earlier != null) {
            return earlier;
        }
        Result result;
        if (refuse) {
            result = new Result(
                    bankKey, operation, Outcome.REFUSED, request.bankPaymentId(), null, "declined by the bank");
        } else {
            String bankPaymentId = operation == Operation.AUTHORISE ? "bp_" + randomHex() : request.bankPaymentId();
            result = new Result(bankKey, operation, Outcome.APPROVED, bankPaymentId, "BNK" + randomHex(), null);
            countsByPayment.merge(request.paymentReference(), NONE.plus(operation), (old, one) -> old.plus(operation));
            LocalDate today = LocalDate.ofInstant(clock.instant(), INDIA);
            switch (operation) {
                case CAPTURE ->
                    movements.add(new Movement(
                            today, request.amountPaise(), result.reference(), "Capture " + request.paymentReference()));
                case REFUND ->
                    movements.add(new Movement(
                            today, -request.amountPaise(), result.reference(), "Refund " + request.paymentReference()));
                case AUTHORISE, VOID -> {} // no money moved
            }
        }
        resultsByKey.put(bankKey, result);
        return result;
    }

    synchronized Optional<Result> find(String bankKey) {
        return Optional.ofNullable(resultsByKey.get(bankKey));
    }

    /** The file for one day in India, in the format that the ledger reads. */
    synchronized String statement(LocalDate day) {
        var csv = new StringBuilder("bank_line_id,value_date,amount_paise,reference,description\n");
        for (Movement m : movements) {
            if (m.day().equals(day)) {
                csv.append("%s,%s,%d,%s,%s\n"
                        .formatted(m.reference(), day, m.amountPaise(), m.reference(), m.description()));
            }
        }
        return csv.toString();
    }

    synchronized Counts counts(String paymentReference) {
        return countsByPayment.getOrDefault(paymentReference, NONE);
    }

    /** Fully random, because the ledger flags references that look nearly the same as typing mistakes. */
    private static String randomHex() {
        return HexFormat.of()
                .toHexDigits(ThreadLocalRandom.current().nextLong())
                .toUpperCase();
    }
}
