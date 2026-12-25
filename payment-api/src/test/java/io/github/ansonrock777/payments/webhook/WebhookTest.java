package io.github.ansonrock777.payments.webhook;

import static io.github.ansonrock777.payments.support.PaymentFixtures.STAFF;
import static io.github.ansonrock777.payments.support.PaymentFixtures.STAFF_PASSWORD;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.httpBasic;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import io.github.ansonrock777.payments.common.Signature;
import io.github.ansonrock777.payments.support.IntegrationTest;
import io.github.ansonrock777.payments.support.JobDriver;
import io.github.ansonrock777.payments.support.PaymentFixtures;
import io.github.ansonrock777.payments.support.PaymentFixtures.Shop;
import io.github.ansonrock777.payments.support.ShopClient;
import io.github.ansonrock777.payments.support.Stubs;
import io.github.ansonrock777.payments.support.TestClock;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.web.servlet.MockMvc;
import tools.jackson.databind.json.JsonMapper;

@IntegrationTest
class WebhookTest {

    @Autowired
    ShopClient api;

    @Autowired
    PaymentFixtures fixtures;

    @Autowired
    JobDriver driver;

    @Autowired
    Stubs.ShopServer server;

    @Autowired
    TestClock clock;

    @Autowired
    MockMvc mvc;

    @Autowired
    JdbcClient jdbc;

    String path;
    Shop shop;

    @BeforeEach
    void newShop() {
        path = "/" + UUID.randomUUID();
        shop = fixtures.newShop(server.url() + path);
    }

    @AfterEach
    void heal() {
        server.answer(200);
    }

    private static String field(Stubs.Request request, String name) {
        return new JsonMapper().readTree(request.body()).get(name).asString();
    }

    /** What the header must be, worked out with the shop's own secret and the time in the header. */
    private static String expected(Stubs.Request r, String... secrets) {
        long t = Long.parseLong(r.signature().substring(2, r.signature().indexOf(',')));
        return Signature.header(List.of(secrets), java.time.Instant.ofEpochSecond(t), r.body());
    }

    @Test
    void theShopHearsEveryResultOnceAndSigned() {
        String id = api.captured(shop);
        api.act(shop, id, "refund", "r");
        driver.runDue(id);
        var received = server.received(path);
        assertThat(received)
                .extracting(r -> field(r, "type"))
                .containsExactlyInAnyOrder("payment.authorised", "payment.captured", "payment.refunded");
        assertThat(received).allSatisfy(r -> {
            assertThat(field(r, "paymentId")).isEqualTo(id);
            assertThat(r.signature()).isEqualTo(expected(r, shop.signingSecret()));
            assertThat(r.text()).doesNotContain("tok_ok");
        });
    }

    @Test
    void T7_shopServerOffThenDeadThenStaffRetryDeliversIt() throws Exception {
        server.answer(500);
        String id = api.pay(shop, "tok_declined").id();
        List<Long> waits = new ArrayList<>();
        for (int i = 0; i < 8; i++) {
            waits.add(driver.runNext(id, "WEBHOOK").toMillis());
        }
        // 1, 2, 4 ... 64 seconds, each with up to a quarter extra.
        for (int i = 1; i < 8; i++) {
            long base = 1000L << (i - 1);
            assertThat(waits.get(i)).isBetween(base - 500, base + base / 4 + 1);
        }
        var dead = driver.one(id, "WEBHOOK");
        assertThat(dead.status()).isEqualTo("DEAD");
        assertThat(dead.lastError()).isEqualTo("The shop answered 500.");
        assertThat(mvc.perform(get("/jobs/dead").with(httpBasic(STAFF, STAFF_PASSWORD)))
                        .andReturn()
                        .getResponse()
                        .getContentAsString())
                .contains("\"id\":" + dead.id() + ",")
                .contains(id);

        server.answer(200);
        mvc.perform(post("/jobs/" + dead.id() + "/retry").with(httpBasic(STAFF, STAFF_PASSWORD)))
                .andExpect(status().isOk());
        driver.runDue(id);
        assertThat(driver.one(id, "WEBHOOK").status()).isEqualTo("DONE");

        var received = server.received(path);
        assertThat(received).hasSize(9);
        // The same event every time, but signed again with a new time.
        assertThat(received).extracting(r -> field(r, "id")).containsOnly(field(received.getFirst(), "id"));
        assertThat(received.getLast().signature())
                .isNotEqualTo(received.getFirst().signature());
        assertThat(jdbc.sql("SELECT action FROM audit_log WHERE entity = 'job' AND entity_id = :id")
                        .param("id", dead.id())
                        .query(String.class)
                        .list())
                .containsExactly("RETRY_JOB");
    }

    /** E30 */
    @Test
    void aRedirectIsNotFollowed() {
        server.answer(302);
        String id = api.pay(shop, "tok_declined").id();
        driver.runDue(id);
        assertThat(server.received("/redirected")).isEmpty();
        assertThat(driver.one(id, "WEBHOOK").lastError()).isEqualTo("The shop answered 302.");
    }

    @Test
    void aShopWithoutAnAddressGetsNoWebhookJob() {
        String id = api.authorised(fixtures.newShop());
        assertThat(driver.of(id)).noneMatch(j -> j.type().equals("WEBHOOK"));
    }

    /** E46 */
    @Test
    void whileASecretIsBeingReplacedBothSecretsSign() throws Exception {
        String reply = mvc.perform(post("/admin/merchants/" + shop.id() + "/signing-secret")
                        .with(httpBasic(STAFF, STAFF_PASSWORD)))
                .andExpect(status().isOk())
                .andReturn()
                .getResponse()
                .getContentAsString();
        String newSecret = new JsonMapper().readTree(reply).get("signingSecret").asString();
        assertThat(newSecret).isNotEqualTo(shop.signingSecret());

        driver.runDue(api.authorised(shop));
        clock.advance(Duration.ofHours(25));
        driver.runDue(api.authorised(shop));

        var received = server.received(path);
        assertThat(received.get(0).signature()).isEqualTo(expected(received.get(0), newSecret, shop.signingSecret()));
        assertThat(received.get(1).signature()).isEqualTo(expected(received.get(1), newSecret));
    }

    /** E45 */
    @Test
    void aReplacedApiKeyStopsWorkingAtOnce() throws Exception {
        String reply = mvc.perform(
                        post("/admin/merchants/" + shop.id() + "/api-key").with(httpBasic(STAFF, STAFF_PASSWORD)))
                .andExpect(status().isOk())
                .andReturn()
                .getResponse()
                .getContentAsString();
        String newKey = new JsonMapper().readTree(reply).get("apiKey").asString();
        assertThat(api.pay(shop, "tok_ok").status()).isEqualTo(401);
        assertThat(api.pay(new Shop(shop.id(), newKey, null), "tok_ok").status())
                .isEqualTo(201);
        assertThat(jdbc.sql("SELECT action FROM audit_log WHERE entity = 'merchant' AND entity_id = :id ORDER BY id")
                        .param("id", shop.id())
                        .query(String.class)
                        .list())
                .containsExactly("CREATE_MERCHANT", "REPLACE_API_KEY");
    }

    @Test
    void replacingTheKeyOfAShopThatDoesNotExistIs404() throws Exception {
        for (String what : new String[] {"api-key", "signing-secret"}) {
            mvc.perform(post("/admin/merchants/999999999/" + what).with(httpBasic(STAFF, STAFF_PASSWORD)))
                    .andExpect(status().isNotFound());
            mvc.perform(post("/admin/merchants/" + shop.id() + "/" + what).with(shop.key()))
                    .andExpect(status().isForbidden());
        }
    }
}
