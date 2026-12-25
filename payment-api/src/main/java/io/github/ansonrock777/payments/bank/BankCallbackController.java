package io.github.ansonrock777.payments.bank;

import io.github.ansonrock777.payments.common.ApiProblem;
import io.github.ansonrock777.payments.common.Signature;
import jakarta.servlet.http.HttpServletRequest;
import java.io.IOException;
import java.time.Clock;
import java.util.List;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.json.JsonMapper;

/** Messages from the bank. There is no login here: the signature is what proves who sent it. */
@RestController
class BankCallbackController {

    private static final int MAX_BYTES = 16 * 1024;

    private final BankEvents events;
    private final JsonMapper json;
    private final Clock clock;
    private final List<String> secret;

    BankCallbackController(
            BankEvents events, JsonMapper json, Clock clock, @Value("${payments.bank.callback-secret}") String secret) {
        if (secret.length() < 32) {
            throw new IllegalStateException("payments.bank.callback-secret must have at least 32 characters");
        }
        this.events = events;
        this.json = json;
        this.clock = clock;
        this.secret = List.of(secret);
    }

    @PostMapping("/bank/callbacks")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void receive(HttpServletRequest request, @RequestHeader(name = "Bank-Signature", required = false) String signature)
            throws IOException {
        byte[] body = request.getInputStream().readNBytes(MAX_BYTES + 1);
        if (body.length > MAX_BYTES) {
            throw new ApiProblem(HttpStatus.CONTENT_TOO_LARGE, "Too large", "A message may have at most 16 KB.");
        }
        // First the signature, on the raw bytes. Nothing in the message is read before that.
        if (!Signature.isGenuine(signature, secret, clock.instant(), body)) {
            throw new ApiProblem(
                    HttpStatus.UNAUTHORIZED, "Unauthorized", "The signature is missing, wrong or too old.");
        }
        BankEvents.Event event;
        try {
            event = json.readValue(body, BankEvents.Event.class);
        } catch (JacksonException e) {
            throw ApiProblem.badRequest("The message is not a valid bank event.");
        }
        events.handle(event);
    }
}
