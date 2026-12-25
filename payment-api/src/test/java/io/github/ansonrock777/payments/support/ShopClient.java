package io.github.ansonrock777.payments.support;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import io.github.ansonrock777.payments.support.PaymentFixtures.Shop;
import java.util.UUID;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import tools.jackson.databind.json.JsonMapper;

/** Calls our API the way a shop does. */
public class ShopClient {

    public record Answer(int status, String body, boolean replayed, String retryAfter) {

        public String field(String name) {
            return new JsonMapper().readTree(body).path(name).asString(null);
        }

        public String state() {
            return field("state");
        }

        public String id() {
            return field("id");
        }
    }

    private final MockMvc mvc;

    public ShopClient(MockMvc mvc) {
        this.mvc = mvc;
    }

    public static String newKey() {
        return UUID.randomUUID().toString();
    }

    public Answer pay(Shop shop, String key, String json) {
        return send(post("/payments")
                .with(shop.key())
                .header("Idempotency-Key", key)
                .contentType(MediaType.APPLICATION_JSON)
                .content(json));
    }

    public Answer pay(Shop shop, String token) {
        return pay(
                shop,
                newKey(),
                "{\"amountPaise\": 49900, \"customerToken\": \"%s\", \"reference\": \"order-118\"}".formatted(token));
    }

    /** A new payment that the bank has approved. */
    public String authorised(Shop shop) {
        Answer answer = pay(shop, "tok_ok");
        if (!"AUTHORISED".equals(answer.state())) {
            throw new IllegalStateException("not authorised: " + answer);
        }
        return answer.id();
    }

    /** A new payment whose money has been taken. */
    public String captured(Shop shop) {
        String id = authorised(shop);
        Answer answer = act(shop, id, "capture", newKey());
        if (!"CAPTURED".equals(answer.state())) {
            throw new IllegalStateException("not captured: " + answer);
        }
        return id;
    }

    /** {@code action} is capture, refund or cancel. */
    public Answer act(Shop shop, String id, String action, String key) {
        return send(post("/payments/" + id + "/" + action).with(shop.key()).header("Idempotency-Key", key));
    }

    public Answer read(Shop shop, String id) {
        return send(get("/payments/" + id).with(shop.key()));
    }

    private Answer send(MockHttpServletRequestBuilder request) {
        try {
            MockHttpServletResponse r = mvc.perform(request).andReturn().getResponse();
            return new Answer(
                    r.getStatus(),
                    r.getContentAsString(),
                    "true".equals(r.getHeader("Idempotent-Replayed")),
                    r.getHeader("Retry-After"));
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }
}
