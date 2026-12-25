package io.github.ansonrock777.payments.payment;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import io.github.ansonrock777.payments.support.IntegrationTest;
import io.github.ansonrock777.payments.support.PaymentFixtures;
import io.github.ansonrock777.payments.support.PaymentFixtures.Shop;
import io.github.ansonrock777.payments.support.ShopClient;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

@IntegrationTest
class PaymentApiTest {

    @Autowired
    MockMvc mvc;

    @Autowired
    PaymentFixtures fixtures;

    Shop shop;

    @BeforeEach
    void newShop() {
        shop = fixtures.newShop();
    }

    private ResultActions create(String amount, String token, String reference) throws Exception {
        return send(
                "{\"amountPaise\": %s, \"customerToken\": %s, \"reference\": %s}".formatted(amount, token, reference));
    }

    private ResultActions send(String body) throws Exception {
        return mvc.perform(post("/payments")
                .with(shop.key())
                .header("Idempotency-Key", ShopClient.newKey())
                .contentType(MediaType.APPLICATION_JSON)
                .content(body));
    }

    @Test
    void aPaymentCanBeCreatedAndReadBack() throws Exception {
        String location = create("49900", "\"tok_ok\"", "\"order-118\"")
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.state").value("AUTHORISED"))
                .andExpect(jsonPath("$.amountPaise").value(49900))
                .andReturn()
                .getResponse()
                .getHeader("Location");
        mvc.perform(get(location).with(shop.key()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.reference").value("order-118"))
                .andExpect(header().exists("X-Request-Id"));
    }

    /** E32. The last one is one more than a long can hold. */
    @ParameterizedTest
    @ValueSource(strings = {"0", "-1", "1.5", "\"500\"", "null", "10000000001", "9223372036854775808"})
    void aBadAmountIsRefused(String amount) throws Exception {
        create(amount, "\"tok_ok\"", "\"order-1\"").andExpect(status().isBadRequest());
    }

    /** E42. The card number must not come back in the error either. */
    @ParameterizedTest
    @ValueSource(strings = {"4242424242424242", "tok_4242424242424242", "tok_", "TOK_OK", ""})
    void anythingThatIsNotATokenIsRefused(String token) throws Exception {
        create("100", "\"" + token + "\"", "\"order-1\"")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.customerToken").exists())
                .andExpect(content().string(not(containsString("4242"))));
    }

    @Test
    void aBadReferenceIsRefused() throws Exception {
        create("100", "\"tok_ok\"", "\"  \"").andExpect(status().isBadRequest());
        create("100", "\"tok_ok\"", "\"a\\u0000b\"").andExpect(status().isBadRequest());
        create("100", "\"tok_ok\"", "\"" + "x".repeat(141) + "\"").andExpect(status().isBadRequest());
    }

    @Test
    void unknownAndRepeatedFieldsAreRefused() throws Exception {
        send("{\"amountPaise\": 1, \"customerToken\": \"tok_ok\", \"reference\": \"a\", \"state\": \"CAPTURED\"}")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").value("Unknown field 'state' is not allowed."));
        send("{\"amountPaise\": 1, \"amountPaise\": 9, \"customerToken\": \"tok_ok\", \"reference\": \"a\"}")
                .andExpect(status().isBadRequest());
    }

    /** E40. The two answers must look the same, or shop 1 learns which IDs exist. */
    @Test
    void shop1CannotTellThatShop2sPaymentExists() throws Exception {
        String theirs = fixtures.newPayment(fixtures.newShop()).publicId();
        for (String id : new String[] {theirs, "pay_does-not-exist"}) {
            mvc.perform(get("/payments/" + id).with(shop.key()))
                    .andExpect(status().isNotFound())
                    .andExpect(jsonPath("$.detail").value("There is no such payment."));
        }
    }
}
