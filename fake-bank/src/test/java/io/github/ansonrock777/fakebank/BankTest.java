package io.github.ansonrock777.fakebank;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.ansonrock777.fakebank.Bank.Counts;
import io.github.ansonrock777.fakebank.Bank.Result;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.SpringBootTest.WebEnvironment;
import org.springframework.boot.test.web.server.LocalServerPort;
import tools.jackson.databind.json.JsonMapper;

/** Over real HTTP, because half of the faults are about what happens on the wire. */
@SpringBootTest(webEnvironment = WebEnvironment.RANDOM_PORT, properties = "bank.hang=50ms")
class BankTest {

    @LocalServerPort
    int port;

    @Autowired
    JsonMapper json;

    private final HttpClient http = HttpClient.newHttpClient();

    private HttpResponse<String> send(String method, String path, String bankKey, String body) throws Exception {
        var request = HttpRequest.newBuilder(URI.create("http://localhost:" + port + path))
                .header("Content-Type", "application/json")
                .method(
                        method,
                        body == null ? HttpRequest.BodyPublishers.noBody() : HttpRequest.BodyPublishers.ofString(body));
        if (bankKey != null) {
            request.header("Bank-Key", bankKey);
        }
        return http.send(request.build(), HttpResponse.BodyHandlers.ofString());
    }

    private HttpResponse<String> capture(String payment, String bankKey) throws Exception {
        return send(
                "POST",
                "/bank/capture",
                bankKey,
                "{\"paymentReference\": \"%s\", \"amountPaise\": 100, \"bankPaymentId\": \"bp_1\"}".formatted(payment));
    }

    private void plan(String bankKey, Fault fault) throws Exception {
        assertThat(send("POST", "/test/faults/" + bankKey + "/" + fault, null, null)
                        .statusCode())
                .isEqualTo(204);
    }

    private int charged(String payment) throws Exception {
        return json.readValue(send("GET", "/test/counts/" + payment, null, null).body(), Counts.class)
                .charged();
    }

    @Test
    void theSameKeyGetsTheFirstResultAgainAndChargesOnce() throws Exception {
        String first = capture("p1", "p1:capture").body();
        assertThat(capture("p1", "p1:capture").body()).isEqualTo(first);
        assertThat(charged("p1")).isEqualTo(1);
    }

    /** This is what makes a mistake in the payment service visible. */
    @Test
    void aNewKeyForTheSamePaymentChargesAgain() throws Exception {
        capture("p2", "p2:a");
        capture("p2", "p2:b");
        assertThat(charged("p2")).isEqualTo(2);
    }

    @Test
    void aFaultIsUsedUpByOneCall() throws Exception {
        plan("p3:capture", Fault.ERROR);
        assertThat(capture("p3", "p3:capture").statusCode()).isEqualTo(500);
        assertThat(charged("p3")).isZero();
        assertThat(capture("p3", "p3:capture").statusCode()).isEqualTo(200);
        assertThat(charged("p3")).isEqualTo(1);
    }

    @Test
    void afterDoThenTimeoutTheStatusTellsTheTruth() throws Exception {
        plan("p4:capture", Fault.DO_THEN_TIMEOUT);
        assertThat(capture("p4", "p4:capture").statusCode()).isEqualTo(503);
        Result status = json.readValue(
                send("GET", "/bank/operations/p4:capture", null, null).body(), Result.class);
        assertThat(status.outcome()).isEqualTo(Bank.Outcome.APPROVED);
        assertThat(charged("p4")).isEqualTo(1);
    }

    @Test
    void afterTimeoutNothingHappenedAndTheKeyIsUnknown() throws Exception {
        plan("p5:capture", Fault.TIMEOUT);
        capture("p5", "p5:capture");
        assertThat(send("GET", "/bank/operations/p5:capture", null, null).statusCode())
                .isEqualTo(404);
        assertThat(charged("p5")).isZero();
    }

    @Test
    void aCutAnswerBreaksOffInTheMiddle() throws Exception {
        plan("p6:capture", Fault.DO_THEN_CUT);
        org.assertj.core.api.Assertions.assertThatThrownBy(() -> capture("p6", "p6:capture"))
                .isInstanceOf(java.io.IOException.class);
        assertThat(charged("p6")).isEqualTo(1);
    }

    @Test
    void theTokenChoosesTheAnswer() throws Exception {
        String body = "{\"paymentReference\": \"p7\", \"amountPaise\": 100, \"customerToken\": \"%s\"}";
        assertThat(send("POST", "/bank/authorise", "p7:a", body.formatted("tok_ok"))
                        .body())
                .contains("APPROVED");
        assertThat(send("POST", "/bank/authorise", "p7:b", body.formatted("tok_declined"))
                        .body())
                .contains("REFUSED");
        assertThat(send("POST", "/bank/authorise", "p7:c", body.formatted("tok_fault_error"))
                        .statusCode())
                .isEqualTo(500);
        // Only the first try is broken.
        assertThat(send("POST", "/bank/authorise", "p7:c", body.formatted("tok_fault_error"))
                        .statusCode())
                .isEqualTo(200);
    }
}
