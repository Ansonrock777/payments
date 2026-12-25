package io.github.ansonrock777.payments.bank;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import io.github.ansonrock777.payments.common.Signature;
import io.github.ansonrock777.payments.support.FakeBankServer;
import io.github.ansonrock777.payments.support.FakeBankServer.Callback;
import io.github.ansonrock777.payments.support.FakeBankServer.Counts;
import io.github.ansonrock777.payments.support.IntegrationTest;
import io.github.ansonrock777.payments.support.JobDriver;
import io.github.ansonrock777.payments.support.PaymentFixtures;
import io.github.ansonrock777.payments.support.PaymentFixtures.Shop;
import io.github.ansonrock777.payments.support.PropertyCheck;
import io.github.ansonrock777.payments.support.Race;
import io.github.ansonrock777.payments.support.ShopClient;
import io.github.ansonrock777.payments.support.ShopClient.Answer;
import io.github.ansonrock777.payments.support.TestClock;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.web.servlet.MockMvc;

/** T5. The bank signs the messages with its own code; the test decides when and how often they arrive. */
@IntegrationTest
class BankCallbackTest {

    private static final String SECRET = "only-for-tests-and-not-a-real-secret";

    @Autowired
    MockMvc mvc;

    @Autowired
    ShopClient api;

    @Autowired
    PaymentFixtures fixtures;

    @Autowired
    FakeBankServer.Bank bank;

    @Autowired
    JobDriver driver;

    @Autowired
    JdbcClient jdbc;

    @Autowired
    TestClock clock;

    Shop shop;

    @BeforeEach
    void newShop() {
        clock.reset(); // the bank signs with the real time
        shop = fixtures.newShop();
    }

    private int deliver(String signature, String body) {
        try {
            var request = post("/bank/callbacks").content(body.getBytes(StandardCharsets.UTF_8));
            if (signature != null) {
                request.header("Bank-Signature", signature);
            }
            return mvc.perform(request).andReturn().getResponse().getStatus();
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    private void deliver(Callback message) {
        assertThat(deliver(message.signature(), message.body())).isEqualTo(204);
    }

    private List<String> history(String id) {
        return jdbc.sql("""
                        SELECT to_state || ' ' || cause FROM payment_history h JOIN payments p ON p.id = h.payment_id
                        WHERE p.public_id = :id ORDER BY h.id
                        """).param("id", id).query(String.class).list();
    }

    @Test
    void T5_aMessageFinishesAPaymentThatIsStillWaiting() {
        String id = api.authorised(shop);
        bank.plan(id + ":capture", "DO_THEN_CUT");
        assertThat(api.act(shop, id, "capture", "k").status()).isEqualTo(202);
        deliver(bank.callback(id + ":capture"));
        assertThat(history(id)).endsWith("CAPTURED CALLBACK");
        assertThat(api.act(shop, id, "capture", "k").state()).isEqualTo("CAPTURED");
        assertThat(driver.of(id))
                .filteredOn(j -> j.type().equals("LEDGER_CAPTURE"))
                .hasSize(1);
    }

    /** E19 */
    @Test
    void T5_theSameMessageTenTimesAtOnceCountsOnce() {
        String id = api.authorised(shop);
        bank.plan(id + ":capture", "DO_THEN_CUT");
        api.act(shop, id, "capture", "k");
        Callback message = bank.callback(id + ":capture");
        var outcomes = Race.run(10, i -> deliver(message.signature(), message.body()));
        assertThat(outcomes).allMatch(o -> o.ok() && o.value() == 204);
        assertThat(history(id)).filteredOn(h -> h.startsWith("CAPTURED")).hasSize(1);
        assertThat(driver.of(id))
                .filteredOn(j -> j.type().equals("LEDGER_CAPTURE"))
                .hasSize(1);
    }

    @Test
    void T5_theMessageMayComeBeforeTheAnswer() throws Exception {
        String id = api.authorised(shop);
        bank.plan(id + ":capture", "DO_THEN_HOLD");
        CompletableFuture<Answer> slow = CompletableFuture.supplyAsync(() -> api.act(shop, id, "capture", "k"));
        bank.waitUntilCharged(id);
        deliver(bank.callback(id + ":capture"));
        bank.release(id + ":capture");
        assertThat(slow.get(10, TimeUnit.SECONDS).state()).isEqualTo("CAPTURED");
        assertThat(history(id)).filteredOn(h -> h.startsWith("CAPTURED")).containsExactly("CAPTURED CALLBACK");
    }

    /** E20, trap 2: REFUNDING may legally go back to CAPTURED, but not because of old news. */
    @Test
    void T5_aLateCaptureMessageDuringARefundChangesNothing() {
        String id = api.captured(shop);
        bank.plan(id + ":refund:1", "ERROR");
        api.act(shop, id, "refund", "r");
        deliver(bank.callback(id + ":capture"));
        deliver(bank.callback(id + ":authorise"));
        assertThat(api.read(shop, id).state()).isEqualTo("REFUNDING");
    }

    /** All messages of a finished payment, in any order and any number of times. */
    @Test
    void T5_anyOrderOfOldMessagesNeverMovesThePayment() {
        String id = api.captured(shop);
        api.act(shop, id, "refund", "r");
        List<String> before = history(id);
        List<Callback> messages = List.of(
                bank.callback(id + ":authorise"), bank.callback(id + ":capture"), bank.callback(id + ":refund:1"));
        PropertyCheck.forAll("callbacks", 1, 30, r -> r.ints(6, 0, 3).boxed().toList(), order -> {
            order.forEach(i -> deliver(messages.get(i)));
            assertThat(history(id)).isEqualTo(before);
        });
        assertThat(bank.counts(id)).isEqualTo(new Counts(1, 1, 1, 0));
    }

    /** E21 */
    @Test
    void aForgedOldOrUnsignedMessageIsRefused() {
        String id = api.authorised(shop);
        bank.plan(id + ":capture", "ERROR");
        api.act(shop, id, "capture", "k");
        String body = """
                {"eventId":"e-%s","bankKey":"%s:capture","outcome":"APPROVED","bankPaymentId":"bp","reference":"R","reason":null}""".formatted(id, id);
        byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
        Instant now = clock.instant();
        String good = Signature.header(List.of(SECRET), now, bytes);

        assertThat(deliver(null, body)).isEqualTo(401);
        assertThat(deliver("", body)).isEqualTo(401);
        assertThat(deliver("t=1,v1=zz", body)).isEqualTo(401);
        assertThat(deliver(Signature.header(List.of("some-other-secret"), now, bytes), body))
                .isEqualTo(401);
        assertThat(deliver(Signature.header(List.of(SECRET), now.minusSeconds(301), bytes), body))
                .isEqualTo(401);
        assertThat(deliver(Signature.header(List.of(SECRET), now.plusSeconds(400), bytes), body))
                .isEqualTo(401);
        assertThat(deliver(good, body.replace("APPROVED", "REFUSED"))).isEqualTo(401);
        // An old signature with a fresh time in front of it.
        assertThat(deliver(
                        Signature.header(List.of(SECRET), now.minusSeconds(301), bytes)
                                .replaceFirst("t=\\d+", "t=" + now.getEpochSecond()),
                        body))
                .isEqualTo(401);
        assertThat(api.read(shop, id).state()).isEqualTo("CAPTURING");

        assertThat(deliver(good, body)).isEqualTo(204);
        assertThat(api.read(shop, id).state()).isEqualTo("CAPTURED");
    }

    @Test
    void aSignedMessageThatMakesNoSenseIsA400Or404() {
        for (String body : List.of(
                "hello",
                "{}",
                "{\"eventId\":\"x1\",\"bankKey\":\"nonsense\",\"outcome\":\"APPROVED\"}",
                "{\"eventId\":\"x2\",\"bankKey\":\"pay_1:refund\",\"outcome\":\"APPROVED\"}",
                "{\"eventId\":\"x3\",\"bankKey\":\"pay_1:capture\",\"outcome\":\"MAYBE\"}")) {
            assertThat(deliver(sign(body), body)).as(body).isEqualTo(400);
        }
        String unknown = "{\"eventId\":\"x4\",\"bankKey\":\"pay_1:capture\",\"outcome\":\"APPROVED\"}";
        assertThat(deliver(sign(unknown), unknown)).isEqualTo(404);
        String huge = " ".repeat(20_000);
        assertThat(deliver(sign(huge), huge)).isEqualTo(413);
    }

    private String sign(String body) {
        return Signature.header(List.of(SECRET), clock.instant(), body.getBytes(StandardCharsets.UTF_8));
    }
}
