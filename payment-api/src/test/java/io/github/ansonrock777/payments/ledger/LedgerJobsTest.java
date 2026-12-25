package io.github.ansonrock777.payments.ledger;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.ansonrock777.payments.support.FakeBankServer;
import io.github.ansonrock777.payments.support.FakeBankServer.Counts;
import io.github.ansonrock777.payments.support.IntegrationTest;
import io.github.ansonrock777.payments.support.JobDriver;
import io.github.ansonrock777.payments.support.PaymentFixtures;
import io.github.ansonrock777.payments.support.PaymentFixtures.Shop;
import io.github.ansonrock777.payments.support.ShopClient;
import io.github.ansonrock777.payments.support.Stubs;
import io.github.ansonrock777.payments.support.TestClock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.simple.JdbcClient;

@IntegrationTest
class LedgerJobsTest {

    @Autowired
    ShopClient api;

    @Autowired
    PaymentFixtures fixtures;

    @Autowired
    JobDriver driver;

    @Autowired
    Stubs.Ledger ledger;

    @Autowired
    FakeBankServer.Bank bank;

    @Autowired
    TestClock clock;

    @Autowired
    JdbcClient jdbc;

    Shop shop;

    @BeforeEach
    void newShop() {
        shop = fixtures.newShop();
    }

    @AfterEach
    void heal() {
        ledger.heal();
    }

    @Test
    void aCaptureAndItsRefundAreEachWrittenOnce() {
        String id = api.captured(shop);
        api.act(shop, id, "refund", "r");
        driver.runDue(id);
        driver.runDue(id);
        assertThat(ledger.entries(id)).containsExactly("/deposits", "/withdrawals");
    }

    /** The time is a pretend one here. The real five minutes are part of the demo. */
    @Test
    void T6_ledgerOffForFiveMinutesThenItCatchesUp() {
        ledger.next(0);
        Instant off = clock.instant();
        List<String> ids = new ArrayList<>();
        for (int i = 0; i < 3; i++) {
            ids.add(api.captured(shop)); // payments still work
        }
        while (clock.instant().isBefore(off.plus(Duration.ofMinutes(5)))) {
            clock.advance(Duration.ofSeconds(1));
            ids.forEach(driver::runDue);
        }
        assertThat(ids).allSatisfy(id -> {
            assertThat(ledger.entries(id)).isEmpty();
            var job = driver.one(id, "LEDGER_CAPTURE");
            assertThat(job.status()).isEqualTo("READY");
            // More tries than a webhook ever gets, and it has not given up.
            assertThat(job.attempts()).isGreaterThan(8);
        });

        ledger.heal();
        clock.advance(Duration.ofSeconds(75));
        ids.forEach(driver::runDue);
        assertThat(ids).allSatisfy(id -> {
            assertThat(ledger.entries(id)).containsExactly("/deposits");
            assertThat(driver.one(id, "LEDGER_CAPTURE").status()).isEqualTo("DONE");
        });
    }

    /** E27 */
    @Test
    void theRefundWaitsUntilTheCaptureIsWritten() {
        ledger.next(500);
        String id = api.captured(shop);
        driver.runDue(id);
        api.act(shop, id, "refund", "r");
        ledger.heal();
        // The refund's job is due at once. The capture's job has to wait after its failure.
        driver.runDue(id);
        assertThat(ledger.entries(id)).isEmpty();
        assertThat(driver.one(id, "LEDGER_REFUND").attempts()).isZero();

        clock.advance(Duration.ofSeconds(2));
        driver.runDue(id);
        assertThat(ledger.entries(id)).containsExactly("/deposits", "/withdrawals");
    }

    /** E28 and E47: our own mistake or a wrong address must never refund a customer. */
    @ParameterizedTest
    @CsvSource({
        "401, application/problem+json",
        "403, application/problem+json",
        "404, text/html",
        "302, text/html",
        "500, application/problem+json",
        "0, -"
    })
    void aProblemThatIsNotARefusalKeepsTheJobAndTheMoney(int status, String type) {
        ledger.next(status, type, null);
        String id = api.captured(shop);
        driver.runDue(id);
        assertThat(driver.one(id, "LEDGER_CAPTURE").status()).isEqualTo("READY");
        assertThat(driver.one(id, "LEDGER_CAPTURE").lastError()).isNotBlank();
        assertThat(api.read(shop, id).state()).isEqualTo("CAPTURED");
        assertThat(driver.of(id)).noneMatch(j -> j.type().equals("SAGA_REFUND"));
    }

    @Test
    void retryAfterIsObeyed() {
        ledger.next(429, "application/problem+json", "120");
        String id = api.captured(shop);
        driver.runDue(id);
        assertThat(driver.one(id, "LEDGER_CAPTURE").runAt())
                .isAfter(clock.instant().plusSeconds(110));
    }

    @Test
    void aKeyConflictIsABugThatAPersonMustLookAt() {
        ledger.next(409);
        String id = api.captured(shop);
        driver.runDue(id);
        assertThat(driver.one(id, "LEDGER_CAPTURE").status()).isEqualTo("DEAD");
        assertThat(api.read(shop, id).state()).isEqualTo("CAPTURED");
    }

    /** The saga: the ledger will never accept the shop's money, so the customer gets it back. */
    @ParameterizedTest
    @ValueSource(ints = {400, 404, 422})
    void whenTheLedgerRefusesForGoodTheCustomerIsRefundedOnce(int status) {
        ledger.next(status);
        String id = api.captured(shop);
        driver.runDue(id);
        driver.runDue(id);
        assertThat(api.read(shop, id).state()).isEqualTo("REFUNDED");
        assertThat(bank.counts(id)).isEqualTo(new Counts(1, 1, 1, 0));
        assertThat(driver.one(id, "LEDGER_CAPTURE").status()).isEqualTo("CANCELLED");
        assertThat(driver.of(id)).noneMatch(j -> j.type().equals("LEDGER_REFUND"));
        assertThat(jdbc.sql("""
                        SELECT cause FROM payment_history h JOIN payments p ON p.id = h.payment_id
                        WHERE p.public_id = :id ORDER BY h.id DESC LIMIT 1
                        """).param("id", id).query(String.class).single()).isEqualTo("SAGA");
    }

    /** The bank says no, then does not answer, then says yes. */
    @Test
    void theSagaDoesNotStopUntilTheCustomerHasTheMoney() {
        String id = api.captured(shop);
        bank.plan(id + ":refund:1", "REFUSE");
        bank.plan(id + ":refund:2", "DO_THEN_CUT");
        ledger.next(422);
        driver.runDue(id);
        assertThat(api.read(shop, id).state()).isEqualTo("CAPTURED");
        clock.advance(Duration.ofSeconds(2));
        driver.runDue(id);
        assertThat(api.read(shop, id).state()).isEqualTo("REFUNDING");
        clock.advance(Duration.ofSeconds(11));
        driver.runDue(id);
        clock.advance(Duration.ofSeconds(11));
        driver.runDue(id);
        assertThat(api.read(shop, id).state()).isEqualTo("REFUNDED");
        assertThat(driver.one(id, "SAGA_REFUND").status()).isEqualTo("DONE");
        assertThat(bank.counts(id).refunded()).isEqualTo(1);
    }

    /** The shop refunded before the ledger refused. The customer must not get the money twice. */
    @Test
    void theSagaAfterARefundByTheShopDoesNotRefundAgain() {
        ledger.next(500);
        String id = api.captured(shop);
        driver.runDue(id);
        api.act(shop, id, "refund", "r");
        ledger.next(422);
        clock.advance(Duration.ofSeconds(2));
        driver.runDue(id);
        assertThat(bank.counts(id).refunded()).isEqualTo(1);
        assertThat(driver.one(id, "SAGA_REFUND").status()).isEqualTo("DONE");
        assertThat(driver.one(id, "LEDGER_REFUND").status()).isEqualTo("CANCELLED");
    }

    /** The shop has already taken its money out. The bank refund cannot be undone, so staff must look. */
    @Test
    void aRefusedRefundEntryIsDeadAndNotASaga() {
        String id = api.captured(shop);
        driver.runDue(id);
        api.act(shop, id, "refund", "r");
        ledger.next(422);
        driver.runDue(id);
        assertThat(driver.one(id, "LEDGER_REFUND").status()).isEqualTo("DEAD");
        assertThat(driver.of(id)).noneMatch(j -> j.type().equals("SAGA_REFUND"));
    }
}
