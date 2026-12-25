package io.github.ansonrock777.payments.payment;

import static io.github.ansonrock777.payments.support.PaymentFixtures.STAFF;
import static io.github.ansonrock777.payments.support.PaymentFixtures.STAFF_PASSWORD;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.httpBasic;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;

import io.github.ansonrock777.payments.payment.algorithm.PaymentState;
import io.github.ansonrock777.payments.support.FakeBankServer;
import io.github.ansonrock777.payments.support.IntegrationTest;
import io.github.ansonrock777.payments.support.JobDriver;
import io.github.ansonrock777.payments.support.PaymentFixtures;
import io.github.ansonrock777.payments.support.PaymentFixtures.Shop;
import io.github.ansonrock777.payments.support.ShopClient;
import io.github.ansonrock777.payments.support.TestClock;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.IntStream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.web.servlet.MockMvc;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

@IntegrationTest
class PaymentAdminTest {

    @Autowired
    MockMvc mvc;

    @Autowired
    JsonMapper json;

    @Autowired
    ShopClient api;

    @Autowired
    PaymentFixtures fixtures;

    @Autowired
    JobDriver driver;

    @Autowired
    FakeBankServer.Bank bank;

    @Autowired
    TestClock clock;

    Shop shop;

    @BeforeEach
    void newShop() {
        shop = fixtures.newShop();
    }

    private JsonNode read(String path) throws Exception {
        var response = mvc.perform(get(path).with(httpBasic(STAFF, STAFF_PASSWORD)))
                .andReturn()
                .getResponse();
        assertThat(response.getStatus()).as(response.getContentAsString()).isEqualTo(200);
        return json.readTree(response.getContentAsString());
    }

    private static List<String> ids(JsonNode page) {
        List<String> ids = new ArrayList<>();
        page.get("items").forEach(row -> ids.add(row.get("id").asString()));
        return ids;
    }

    @Test
    void showsTheNewestFirstAndOlderOnesWithoutGapsOrRepeatsEvenIfNewOnesArrive() throws Exception {
        List<String> newestFirst = IntStream.range(0, PaymentAdmin.PAGE + 5)
                .mapToObj(i -> fixtures.newPayment(shop).publicId())
                .toList()
                .reversed();
        JsonNode first = read("/admin/payments");
        assertThat(first.get("more").asBoolean()).isTrue();
        assertThat(ids(first)).isEqualTo(newestFirst.subList(0, PaymentAdmin.PAGE));

        fixtures.newPayment(shop); // would push one row onto "page 2"
        JsonNode second = read("/admin/payments?before=" + ids(first).getLast());
        assertThat(ids(second).subList(0, 5)).isEqualTo(newestFirst.subList(PaymentAdmin.PAGE, newestFirst.size()));
    }

    @Test
    void filtersByStateAndCountsTheWaitingOnesOfAllShops() throws Exception {
        int before = read("/admin/payments").get("waiting").asInt();
        String waiting = fixtures.newPayment(shop, PaymentState.AUTHORISING).publicId();
        String approved = fixtures.newPayment(shop, PaymentState.AUTHORISING, PaymentState.AUTHORISED)
                .publicId();

        JsonNode page = read("/admin/payments?state=AUTHORISING&state=CAPTURING");
        assertThat(ids(page)).contains(waiting).doesNotContain(approved);
        assertThat(page.get("waiting").asInt()).isEqualTo(before + 1);
        assertThat(page.get("items").get(0).get("shop").asString()).isEqualTo("Test shop");
        assertThat(page.get("items").get(0).get("amountPaise").asLong()).isEqualTo(49_900);
    }

    /** What the timeline of the console is drawn from: a bank that did not answer, and recovery that asked again. */
    @Test
    void theDetailTellsTheWholeStory() throws Exception {
        String id = api.authorised(shop);
        bank.plan(id + ":capture", "DO_THEN_TIMEOUT");
        assertThat(api.act(shop, id, "capture", "k").state()).isEqualTo("CAPTURING");
        clock.advance(Duration.ofSeconds(30));
        driver.runDue(id);

        JsonNode detail = read("/admin/payments/" + id);
        List<String> steps = new ArrayList<>();
        detail.get("history")
                .forEach(s -> steps.add(
                        s.get("state").asString() + " " + s.get("cause").asString()));
        assertThat(steps)
                .containsExactly(
                        "CREATED API", "AUTHORISING API", "AUTHORISED API", "CAPTURING API", "CAPTURED RECOVERY");
        assertThat(detail.get("captureReference").asString()).isNotBlank();
        assertThat(detail.get("refundReference").isNull()).isTrue();
        assertThat(detail.get("now").asString()).isNotBlank();
        JsonNode job = detail.get("jobs")
                .valueStream()
                .filter(j -> j.get("type").asString().equals("EXPIRE_HOLD"))
                .findFirst()
                .orElseThrow();
        assertThat(job.get("maxAttempts").asInt()).isEqualTo(20);
        assertThat(job.get("paymentReference").asString()).isEqualTo("order-118");
    }

    @Test
    void anUnknownPaymentIsA404AndAnUnknownStateA400() throws Exception {
        for (var call :
                List.of(List.of("/admin/payments/pay_nothing", 404), List.of("/admin/payments?state=NOPE", 400))) {
            assertThat(mvc.perform(get((String) call.get(0)).with(httpBasic(STAFF, STAFF_PASSWORD)))
                            .andReturn()
                            .getResponse()
                            .getStatus())
                    .isEqualTo(call.get(1));
        }
    }

    @Test
    void aShopCannotLookAtIt() throws Exception {
        String id = api.authorised(shop);
        for (String path : List.of("/admin/payments", "/admin/payments/" + id)) {
            assertThat(mvc.perform(get(path).with(shop.key()))
                            .andReturn()
                            .getResponse()
                            .getStatus())
                    .isEqualTo(403);
        }
    }
}
