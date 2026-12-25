package io.github.ansonrock777.fakebank;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.time.Duration;
import java.time.Instant;
import java.util.HexFormat;
import java.util.List;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import tools.jackson.databind.json.JsonMapper;

/** Tells the payment service a result by itself, signed. It does not care if the message arrives. */
@Component
class Callbacks {

    /** The event ID belongs to the result, so the same news always has the same ID. */
    record Event(
            String eventId,
            String bankKey,
            Bank.Outcome outcome,
            String bankPaymentId,
            String reference,
            String reason) {}

    record Signed(String signature, String body) {}

    private static final Logger log = LoggerFactory.getLogger(Callbacks.class);

    private final JsonMapper json;
    private final String url;
    private final String secret;
    private final HttpClient http =
            HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(2)).build();

    Callbacks(
            JsonMapper json,
            @Value("${bank.callback-url}") String url,
            @Value("${bank.callback-secret}") String secret) {
        this.json = json;
        this.url = url;
        this.secret = secret;
    }

    Signed sign(Bank.Result r) {
        String body = json.writeValueAsString(new Event(
                "bev_" + r.bankKey(), r.bankKey(), r.outcome(), r.bankPaymentId(), r.reference(), r.reason()));
        long t = Instant.now().getEpochSecond();
        return new Signed("t=" + t + ",v1=" + hmac(t + "." + body), body);
    }

    /** One message per delay, in the background. No address means no messages. */
    void send(Bank.Result result, List<Duration> delays) {
        if (url.isBlank()) {
            return;
        }
        for (Duration delay : delays) {
            Thread.startVirtualThread(() -> {
                try {
                    Thread.sleep(delay);
                    Signed message = sign(result);
                    http.send(
                            HttpRequest.newBuilder(URI.create(url))
                                    .timeout(Duration.ofSeconds(5))
                                    .header("Content-Type", "application/json")
                                    .header("Bank-Signature", message.signature())
                                    .POST(HttpRequest.BodyPublishers.ofString(message.body()))
                                    .build(),
                            HttpResponse.BodyHandlers.discarding());
                } catch (Exception e) {
                    log.info("Callback for {} was lost: {}", result.bankKey(), e.toString());
                }
            });
        }
    }

    private String hmac(String text) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            return HexFormat.of().formatHex(mac.doFinal(text.getBytes(StandardCharsets.UTF_8)));
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException(e);
        }
    }
}
