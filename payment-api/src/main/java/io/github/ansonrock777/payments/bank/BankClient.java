package io.github.ansonrock777.payments.bank;

import io.github.ansonrock777.payments.payment.Payment;
import io.github.ansonrock777.payments.payment.algorithm.BankKey;
import io.github.ansonrock777.payments.payment.algorithm.BankOperation;
import java.net.http.HttpClient;
import java.time.Duration;
import java.util.Locale;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionSynchronizationManager;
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

    BankClient(
            @Value("${payments.bank.url}") String url,
            @Value("${payments.bank.connect-timeout}") Duration connectTimeout,
            @Value("${payments.bank.read-timeout}") Duration readTimeout) {
        var factory = new JdkClientHttpRequestFactory(
                HttpClient.newBuilder().connectTimeout(connectTimeout).build());
        factory.setReadTimeout(readTimeout);
        this.http = RestClient.builder().baseUrl(url).requestFactory(factory).build();
    }

    /** Safe to repeat: the same payment and attempt always send the same bank key. */
    public BankAnswer perform(BankKey key, Payment payment) {
        refuseInsideTransaction();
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
        refuseInsideTransaction();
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

    /** A slow bank inside a transaction would hold row locks and a database connection. */
    private static void refuseInsideTransaction() {
        if (TransactionSynchronizationManager.isActualTransactionActive()) {
            throw new IllegalStateException("never call the bank inside a database transaction");
        }
    }
}
