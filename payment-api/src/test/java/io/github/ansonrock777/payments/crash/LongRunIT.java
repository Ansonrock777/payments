package io.github.ansonrock777.payments.crash;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.ansonrock777.payments.support.FakeBankServer;
import io.github.ansonrock777.payments.support.FakeBankServer.Counts;
import io.github.ansonrock777.payments.support.PaymentFixtures.Shop;
import io.github.ansonrock777.payments.support.PostgresTestDatabase;
import io.github.ansonrock777.payments.support.PropertyCheck;
import io.github.ansonrock777.payments.support.ShopClient.Answer;
import io.github.ansonrock777.payments.support.Stubs;
import java.io.IOException;
import java.sql.Connection;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.random.RandomGenerator;
import org.junit.jupiter.api.Test;

/**
 * M4.3: many payments at once while everything goes wrong. The bank breaks four calls in ten and sends its
 * messages late, twice or never; the ledger fails now and then; and we pull our own plug twice. In the end
 * the bank, our database and the ledger must agree about every single payment.
 *
 * <p>Repeat a run with {@code "-Dlongrun.seed=<seed>"}. The faults are then the same; the threads still
 * take turns as they like. {@code "-Dlongrun.payments=1000"} makes it longer.
 */
class LongRunIT {

    private static final int THREADS = 8;

    @Test
    void whateverGoesWrongTheBooksAgree() throws Exception {
        long seed = Long.getLong("longrun.seed", RandomGenerator.getDefault().nextInt(1_000_000));
        int payments = Integer.getInteger("longrun.payments", 80);
        System.out.println("Long run: \"-Dlongrun.seed=" + seed + "\" payments=" + payments);

        int port = RunningApp.freePort();
        var postgres = PostgresTestDatabase.newContainer();
        postgres.start();
        var bank = new FakeBankServer.Bank(List.of(
                "--bank.chaos-seed=" + seed,
                "--bank.hang=800ms", // longer than the app's read timeout here (500 ms)
                "--bank.callback-url=http://localhost:" + port + "/bank/callbacks",
                "--bank.callback-secret=" + RunningApp.BANK_SECRET));
        var ledger = new Stubs.Ledger();
        ledger.failOneIn(5);
        var shopServer = new Stubs.ShopServer();
        var app = new RunningApp[] {new RunningApp(postgres, port, bank.url(), ledger.url(), null)};
        try (var pool = Executors.newFixedThreadPool(THREADS)) {
            Shop shop = app[0].newShop(shopServer.url() + "/hooks");
            Instant end = Instant.now().plus(Duration.ofSeconds(120).plusMillis(payments * 200L));
            List<Future<String>> shops = new ArrayList<>();
            for (int i = 0; i < payments; i++) {
                int n = i;
                shops.add(pool.submit(() -> live(app, shop, n, PropertyCheck.random(seed + n), end)));
            }
            for (int kill = 1; kill <= 2; kill++) {
                waitFor(shops, payments * kill / 3, end);
                app[0].close();
                app[0] = new RunningApp(postgres, port, bank.url(), ledger.url(), null);
            }
            List<String> ids = new ArrayList<>();
            for (Future<String> f : shops) {
                ids.add(f.get());
            }
            while (number(postgres, """
                    SELECT count(*) FROM jobs WHERE status IN ('READY', 'RUNNING') AND type <> 'EXPIRE_HOLD'
                    """) > 0) {
                assertThat(Instant.now()).as("jobs still open").isBefore(end);
                Thread.sleep(200);
            }

            Map<String, Integer> states = new TreeMap<>();
            for (String id : ids) {
                String state = app[0].read(shop, id).state();
                states.merge(state, 1, Integer::sum);
                Counts counts = bank.counts(id);
                List<String> entries = ledger.entries(id);
                switch (state) {
                    case "FAILED" -> {
                        assertThat(counts.charged()).as(id).isZero();
                        assertThat(entries).as(id).isEmpty();
                    }
                    case "AUTHORISED" -> assertThat(counts).as(id).isEqualTo(new Counts(1, 0, 0, 0));
                    case "VOIDED" -> assertThat(counts).as(id).isEqualTo(new Counts(1, 0, 0, 1));
                    case "CAPTURED" -> {
                        assertThat(counts).as(id).isEqualTo(new Counts(1, 1, 0, 0));
                        assertThat(entries).as(id).containsExactly("/deposits");
                    }
                    case "REFUNDED" -> {
                        assertThat(counts).as(id).isEqualTo(new Counts(1, 1, 1, 0));
                        assertThat(entries).as(id).containsExactly("/deposits", "/withdrawals");
                    }
                    default -> throw new AssertionError(id + " is still " + state);
                }
            }
            System.out.println("Long run finished: " + states);
            assertThat(states).containsKeys("CAPTURED", "REFUNDED", "FAILED");
            assertThat(number(postgres, "SELECT count(*) FROM idempotency_keys WHERE status <> 'DONE'"))
                    .isZero();
            assertThat(number(postgres, "SELECT count(*) FROM jobs WHERE status = 'DEAD'"))
                    .isZero();
        } finally {
            app[0].close();
            shopServer.stop();
            ledger.stop();
            bank.stop();
            postgres.stop();
        }
    }

    /** One customer: pay, and then capture, cancel, or capture and refund. */
    private static String live(RunningApp[] app, Shop shop, int n, RandomGenerator random, Instant end)
            throws Exception {
        Answer created = insist(() -> app[0].pay(shop, "pay-" + n, "tok_ok"), end);
        String id = created.id();
        if (!created.state().equals("AUTHORISED")) {
            return id;
        }
        int plan = random.nextInt(10);
        if (plan == 0) {
            insist(() -> app[0].act(shop, id, "cancel", "cancel-" + n), end);
            return id;
        }
        Answer captured = insist(() -> app[0].act(shop, id, "capture", "capture-" + n), end);
        if (plan >= 6 && captured.state().equals("CAPTURED")) {
            insist(() -> app[0].act(shop, id, "refund", "refund-" + n), end);
        }
        return id;
    }

    /** Asks again with the same key, also when the app has just died. */
    private static Answer insist(CrashIT.Call call, Instant end) throws Exception {
        while (true) {
            try {
                return CrashIT.askUntilDone(call, end);
            } catch (IOException appIsDown) {
                assertThat(Instant.now()).isBefore(end);
                Thread.sleep(200);
            }
        }
    }

    private static void waitFor(List<Future<String>> shops, int finished, Instant end) throws Exception {
        while (shops.stream().filter(Future::isDone).count() < finished) {
            assertThat(Instant.now()).isBefore(end);
            Thread.sleep(50);
        }
    }

    private static int number(org.testcontainers.postgresql.PostgreSQLContainer postgres, String sql) throws Exception {
        try (Connection c = PostgresTestDatabase.connectAsApp(postgres);
                var rs = c.createStatement().executeQuery(sql)) {
            rs.next();
            return rs.getInt(1);
        }
    }
}
