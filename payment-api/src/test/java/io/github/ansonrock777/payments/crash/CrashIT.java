package io.github.ansonrock777.payments.crash;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.ansonrock777.payments.common.CrashPoints;
import io.github.ansonrock777.payments.support.FakeBankServer;
import io.github.ansonrock777.payments.support.FakeBankServer.Counts;
import io.github.ansonrock777.payments.support.PaymentFixtures.Shop;
import io.github.ansonrock777.payments.support.PostgresTestDatabase;
import io.github.ansonrock777.payments.support.ShopClient.Answer;
import io.github.ansonrock777.payments.support.Stubs;
import java.io.IOException;
import java.sql.Connection;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.testcontainers.postgresql.PostgreSQLContainer;
import tools.jackson.databind.json.JsonMapper;

/**
 * T4: the app dies between any two steps of a capture. After a restart the shop asks again with the same
 * key, and everything must be right: charged once, one ledger entry, the shop told, the key finished.
 */
class CrashIT {

    private static PostgreSQLContainer postgres;
    private static FakeBankServer.Bank bank;
    private static Stubs.Ledger ledger;
    private static Stubs.ShopServer shopServer;

    @BeforeAll
    static void start() throws Exception {
        postgres = PostgresTestDatabase.newContainer();
        postgres.start();
        bank = new FakeBankServer.Bank(List.of("--bank.callback-url=")); // no messages: recovery is on its own
        ledger = new Stubs.Ledger();
        shopServer = new Stubs.ShopServer();
    }

    @AfterAll
    static void stop() {
        shopServer.stop();
        ledger.stop();
        bank.stop();
        postgres.stop();
    }

    @ParameterizedTest
    @ValueSource(
            strings = {
                "before-first-commit:CAPTURE",
                "before-bank:CAPTURE",
                "after-bank:CAPTURE",
                "before-second-commit:CAPTURE",
                "before-reply:CAPTURE",
                "job-claimed:LEDGER_CAPTURE",
                "job-worked:LEDGER_CAPTURE",
                "job-worked:WEBHOOK",
                "before-second-commit:AUTHORISE"
            })
    void T4_aCrashAtAnyMomentEndsWithOneCharge(String moment) throws Exception {
        String path = "/" + UUID.randomUUID();
        int port = RunningApp.freePort();
        Shop shop;
        String id = null;
        try (var app = new RunningApp(postgres, port, bank.url(), ledger.url(), moment)) {
            shop = app.newShop(shopServer.url() + path);
            try {
                id = app.pay(shop, "create", "tok_ok").id();
                app.act(shop, id, "capture", "capture");
            } catch (IOException theServerIsGone) {
                // what a shop sees when we crash
            }
            assertThat(app.waitForExit()).isEqualTo(CrashPoints.EXIT_CODE);
        }
        try (var app = new RunningApp(postgres, port, bank.url(), ledger.url(), null)) {
            Instant end = Instant.now().plus(Duration.ofSeconds(30));
            id = askUntilDone(() -> app.pay(shop, "create", "tok_ok"), end).id();
            String payment = id;
            Answer captured = askUntilDone(() -> app.act(shop, payment, "capture", "capture"), end);
            assertThat(captured.state()).isEqualTo("CAPTURED");

            while (ledger.entries(id).isEmpty() || openJobs(id) > 0) {
                assertThat(Instant.now()).as("jobs still open").isBefore(end);
                Thread.sleep(100);
            }
        }
        assertThat(bank.counts(id)).isEqualTo(new Counts(1, 1, 0, 0));
        assertThat(ledger.entries(id)).containsExactly("/deposits");
        // The shop may hear an event twice, but then with the same ID.
        assertThat(shopServer.received(path).stream()
                        .map(r -> new JsonMapper().readTree(r.body()))
                        .map(e -> e.get("type").asString() + e.get("id").asString())
                        .distinct()
                        .map(s -> s.substring(0, s.indexOf("evt_"))))
                .containsExactlyInAnyOrder("payment.authorised", "payment.captured");
        assertThat(count("""
                SELECT count(*) FROM idempotency_keys k JOIN payments p ON p.id = k.payment_id
                WHERE k.status <> 'DONE' AND p.public_id = ?
                """, id)).isZero();
    }

    interface Call {
        Answer make() throws Exception;
    }

    /** What a well-behaved shop does: the same request with the same key until there is a final answer. */
    static Answer askUntilDone(Call call, Instant end) throws Exception {
        while (true) {
            Answer answer = call.make();
            if (answer.status() == 200 || answer.status() == 201) {
                return answer;
            }
            assertThat(answer.status()).as(answer.body()).isIn(202, 409, 429);
            assertThat(Instant.now()).as("still no final answer: " + answer).isBefore(end);
            Thread.sleep(200);
        }
    }

    private static int openJobs(String paymentId) throws Exception {
        return count("""
                SELECT count(*) FROM jobs j JOIN payments p ON p.id = j.payment_id
                WHERE j.status IN ('READY', 'RUNNING') AND j.type <> 'EXPIRE_HOLD' AND p.public_id = ?
                """, paymentId);
    }

    private static int count(String sql, String parameter) throws Exception {
        try (Connection c = PostgresTestDatabase.connectAsApp(postgres);
                var st = c.prepareStatement(sql)) {
            st.setString(1, parameter);
            try (var rs = st.executeQuery()) {
                rs.next();
                return rs.getInt(1);
            }
        }
    }
}
