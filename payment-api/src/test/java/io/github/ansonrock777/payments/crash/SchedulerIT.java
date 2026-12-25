package io.github.ansonrock777.payments.crash;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.ansonrock777.payments.support.FakeBankServer;
import io.github.ansonrock777.payments.support.PaymentFixtures.Shop;
import io.github.ansonrock777.payments.support.PostgresTestDatabase;
import io.github.ansonrock777.payments.support.Stubs;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.Test;

/** The real app, which reads the table only once an hour here. So whatever runs, ran because of the heap. */
class SchedulerIT {

    private static void waitForEntries(Stubs.Ledger ledger, String id, String... expected) throws InterruptedException {
        Instant end = Instant.now().plus(Duration.ofSeconds(10));
        while (ledger.entries(id).size() < expected.length && Instant.now().isBefore(end)) {
            Thread.sleep(50);
        }
        assertThat(ledger.entries(id)).containsExactly(expected);
    }

    @Test
    void newJobsWakeItUpAndARestartRebuildsTheHeap() throws Exception {
        String[] onceAnHour = {"--payments.jobs.reload-every=1h"};
        int port = RunningApp.freePort();
        var postgres = PostgresTestDatabase.newContainer();
        postgres.start();
        var bank = new FakeBankServer.Bank(List.of("--bank.callback-url="));
        var ledger = new Stubs.Ledger();
        try {
            Shop shop;
            String waiting;
            try (var app = new RunningApp(postgres, port, bank.url(), ledger.url(), null, onceAnHour)) {
                shop = app.newShop("http://localhost:1/nobody");
                String id = app.pay(shop, "p1", "tok_ok").id();
                app.act(shop, id, "capture", "c1");
                waitForEntries(ledger, id, "/deposits"); // woken up by the new job
                ledger.next(500);
                app.act(shop, id, "refund", "r1");
                Thread.sleep(500);
                ledger.heal();
                waitForEntries(ledger, id, "/deposits", "/withdrawals"); // woken up by the retry

                ledger.next(0);
                waiting = app.pay(shop, "p2", "tok_ok").id();
                app.act(shop, waiting, "capture", "c2");
                app.act(shop, waiting, "refund", "r2");
            }
            ledger.heal();
            assertThat(ledger.entries(waiting)).isEmpty();
            try (var app = new RunningApp(postgres, port, bank.url(), ledger.url(), null, onceAnHour)) {
                // The refund's job was blocked at the start. The end of the capture's job wakes it up.
                waitForEntries(ledger, waiting, "/deposits", "/withdrawals");
            }
        } finally {
            ledger.stop();
            bank.stop();
            postgres.stop();
        }
    }
}
