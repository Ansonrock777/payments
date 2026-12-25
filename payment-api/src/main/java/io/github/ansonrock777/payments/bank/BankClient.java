package io.github.ansonrock777.payments.bank;

import io.github.ansonrock777.payments.common.OutgoingHttp;
import io.github.ansonrock777.payments.payment.Payment;
import io.github.ansonrock777.payments.payment.algorithm.BankKey;
import io.github.ansonrock777.payments.payment.algorithm.BankOperation;
import java.time.LocalDate;
import java.util.Locale;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

/** Talks to the bank. It never throws for a bad line: whatever is not a clear answer is "unknown". */
@Component
public class BankClient {

    private static final Logger log = LoggerFactory.getLogger(BankClient.class);

    private enum Outcome {
        APPROVED,
        REFUSED
    }

    private record Request(String paymentReference, long amountPaise, String customerToken, String bankPaymentId) {}

    private record Result(String bankKey, Outcome outcome, String bankPaymentId, String reference, String reason) {}

    private final RestClient http;

    BankClient(OutgoingHttp outgoing, @Value("${payments.bank.url}") String url) {
        this.http = outgoing.client().baseUrl(url).build();
    }

    /** Safe to repeat: the same payment and attempt always send the same bank key. */
    public BankAnswer perform(BankKey key, Payment payment) {
        boolean first = key.operation() == BankOperation.AUTHORISE;
        try {
            return read(
                    key,
                    http.post()
                            .uri("/bank/{operation}", key.operation().name().toLowerCase(Locale.ROOT))
                            .header("Bank-Key", key.toString())
                            .contentType(MediaType.APPLICATION_JSON)
                            .body(new Request(
                                    payment.publicId(),
                                    payment.amountPaise(),
                                    first ? payment.customerToken() : null,
                                    payment.bankPaymentId()))
                            .retrieve()
                            .body(Result.class));
        } catch (RestClientException e) {
            return unknown(key, e);
        }
    }

    public BankAnswer status(BankKey key) {
        try {
            return read(
                    key,
                    http.get()
                            .uri("/bank/operations/{key}", key.toString())
                            .retrieve()
                            .body(Result.class));
        } catch (HttpClientErrorException e) {
            return e.getStatusCode() == HttpStatus.NOT_FOUND ? new BankAnswer.NeverSeen() : unknown(key, e);
        } catch (RestClientException e) {
            return unknown(key, e);
        }
    }

    /** The list of all money that moved on this day in India, as CSV. Empty if the bank does not answer. */
    public Optional<String> statement(LocalDate day) {
        try {
            return Optional.ofNullable(
                    http.get().uri("/bank/statement?day={day}", day).retrieve().body(String.class));
        } catch (RestClientException e) {
            log.warn("No file from the bank for {}: {}", day, e.getMessage());
            return Optional.empty();
        }
    }

    private static BankAnswer read(BankKey key, Result result) {
        if (result == null || result.outcome() == null || !key.toString().equals(result.bankKey())) {
            log.warn("The bank's answer for {} makes no sense", key);
            return new BankAnswer.Unknown();
        }
        return new BankAnswer.Known(
                result.outcome() == Outcome.APPROVED, result.bankPaymentId(), result.reference(), result.reason());
    }

    private static BankAnswer unknown(BankKey key, RestClientException e) {
        log.warn("No clear answer from the bank for {}: {}", key, e.getMessage());
        return new BankAnswer.Unknown();
    }
}
