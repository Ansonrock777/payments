package io.github.ansonrock777.payments.ledger;

import io.github.ansonrock777.payments.common.OutgoingHttp;
import java.time.Duration;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import org.springframework.http.client.ClientHttpResponse;
import org.springframework.stereotype.Component;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

/** Writes money movements into Project A. */
@Component
public class LedgerClient {

    public sealed interface Answer {}

    /** Written now, or already there from an earlier try with the same key. */
    public record Written() implements Answer {}

    /** The ledger is off, busy or broken, or our own login is wrong. Nobody refused anything. */
    public record TryLater(String reason, Duration atLeast) implements Answer {}

    /** The ledger understood us and said no. Asking again gives the same answer. */
    public record Refused(String reason) implements Answer {}

    /** Our key was used before with other data. That is a bug on our side. */
    public record KeyConflict(String reason) implements Answer {}

    public record Entry(long accountId, long amountPaise, String bankReference, String memo) {}

    private final RestClient http;

    LedgerClient(
            OutgoingHttp outgoing,
            @Value("${payments.ledger.url}") String url,
            @Value("${payments.ledger.username}") String username,
            @Value("${payments.ledger.password}") String password) {
        this.http = outgoing.client()
                .baseUrl(url)
                .defaultHeaders(h -> h.setBasicAuth(username, password))
                .build();
    }

    public Answer deposit(String key, Entry entry) {
        return post("/deposits", key, entry);
    }

    public Answer withdraw(String key, Entry entry) {
        return post("/withdrawals", key, entry);
    }

    private Answer post(String path, String key, Entry entry) {
        try {
            return http.post()
                    .uri(path)
                    .header("Idempotency-Key", key)
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(entry)
                    .exchange((request, response) -> read(response));
        } catch (ResourceAccessException e) {
            return new TryLater("The ledger did not answer.", null);
        } catch (RestClientException e) {
            return new TryLater("The ledger's answer makes no sense.", null);
        }
    }

    private static Answer read(ClientHttpResponse response) throws java.io.IOException {
        int status = response.getStatusCode().value();
        return switch (status) {
            case 200, 201 -> new Written();
            case 409 -> new KeyConflict("The ledger says this key was used with other data (409).");
            case 400, 404, 422 ->
                // A wrong address in our settings gives 404 too. Only the ledger itself may refuse, or a typo
                // of ours would refund every customer.
                MediaType.APPLICATION_PROBLEM_JSON.isCompatibleWith(
                                response.getHeaders().getContentType())
                        ? new Refused("The ledger refused it (%d): %s".formatted(status, detail(response)))
                        : new TryLater(
                                "Something that is not the ledger answered %d. Check its address.".formatted(status),
                                null);
            case 401, 403 ->
                new TryLater("The ledger does not accept our login (%d). Check the settings.".formatted(status), null);
            default -> new TryLater("The ledger answered %d.".formatted(status), retryAfter(response));
        };
    }

    private static String detail(ClientHttpResponse response) throws java.io.IOException {
        ProblemDetail problem = tools.jackson.databind.json.JsonMapper.shared()
                .readValue(response.getBody().readNBytes(8192), ProblemDetail.class);
        return problem.getDetail();
    }

    private static Duration retryAfter(ClientHttpResponse response) {
        String seconds = response.getHeaders().getFirst(HttpHeaders.RETRY_AFTER);
        // It may also be a date. Then our own waiting time is good enough.
        return seconds != null && seconds.matches("\\d{1,5}") ? Duration.ofSeconds(Long.parseLong(seconds)) : null;
    }
}
