package io.github.ansonrock777.payments.merchant;

import static io.github.ansonrock777.payments.support.PaymentFixtures.STAFF;
import static io.github.ansonrock777.payments.support.PaymentFixtures.STAFF_PASSWORD;
import static io.github.ansonrock777.payments.support.PaymentFixtures.bearer;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.httpBasic;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import io.github.ansonrock777.payments.security.SecretBox;
import io.github.ansonrock777.payments.support.IntegrationTest;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

@IntegrationTest
class MerchantApiTest {

    @Autowired
    MockMvc mvc;

    @Autowired
    JdbcClient jdbc;

    @Autowired
    JsonMapper json;

    private ResultActions create(String body) throws Exception {
        return mvc.perform(post("/admin/merchants")
                .with(httpBasic(STAFF, STAFF_PASSWORD))
                .contentType(MediaType.APPLICATION_JSON)
                .content(body));
    }

    @Test
    void theKeyWorksAndNeitherSecretIsStoredAsText(@Autowired SecretBox box) throws Exception {
        JsonNode shop = json.readTree(create(
                        "{\"name\": \"Shop 1\", \"webhookUrl\": \"http://localhost:8092/hooks\", \"ledgerAccountId\": 7}")
                .andExpect(status().isCreated())
                .andReturn()
                .getResponse()
                .getContentAsString());
        String apiKey = shop.get("apiKey").asString();
        String secret = shop.get("signingSecret").asString();

        // 404 and not 401: the key was accepted, the payment does not exist.
        mvc.perform(get("/payments/pay_x").with(bearer(apiKey))).andExpect(status().isNotFound());

        String row = jdbc.sql("SELECT m::text FROM merchants m WHERE id = :id")
                .param("id", shop.get("id").asLong())
                .query(String.class)
                .single();
        assertThat(row).doesNotContain(apiKey).doesNotContain(secret);
        byte[] stored = jdbc.sql("SELECT signing_secret FROM merchants WHERE id = :id")
                .param("id", shop.get("id").asLong())
                .query(byte[].class)
                .single();
        assertThat(new String(stored, StandardCharsets.ISO_8859_1)).doesNotContain(secret);
        assertThat(box.open(stored)).isEqualTo(secret);
    }

    @Test
    void addingAShopLeavesAnAuditRow() throws Exception {
        long id = json.readTree(create("{\"name\": \"Shop 2\", \"ledgerAccountId\": 7}")
                        .andReturn()
                        .getResponse()
                        .getContentAsString())
                .get("id")
                .asLong();
        assertThat(jdbc.sql(
                                "SELECT actor || ' ' || action FROM audit_log WHERE entity = 'merchant' AND entity_id = :id")
                        .param("id", id)
                        .query(String.class)
                        .list())
                .containsExactly("staff CREATE_MERCHANT");
    }

    @ParameterizedTest
    @ValueSource(
            strings = {
                "{\"ledgerAccountId\": 1}",
                "{\"name\": \"Shop\"}",
                "{\"name\": \"Shop\", \"ledgerAccountId\": 0}",
                "{\"name\": \"Shop\", \"ledgerAccountId\": 1, \"webhookUrl\": \"file:///etc/passwd\"}",
                "{\"name\": \"Shop\", \"ledgerAccountId\": 1, \"webhookUrl\": \"not a url\"}"
            })
    void badShopsAreRefused(String body) throws Exception {
        create(body).andExpect(status().isBadRequest());
    }
}
