package io.github.ansonrock777.payments.e2e;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.ansonrock777.payments.support.E2eTest;
import io.github.ansonrock777.payments.support.FakeBankServer;
import io.github.ansonrock777.payments.support.JobDriver;
import io.github.ansonrock777.payments.support.PaymentFixtures;
import io.github.ansonrock777.payments.support.PaymentFixtures.Shop;
import io.github.ansonrock777.payments.support.Race;
import io.github.ansonrock777.payments.support.RealLedger;
import io.github.ansonrock777.payments.support.ShopClient;
import io.github.ansonrock777.payments.support.TestClock;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

@E2eTest
class RealLedgerTest {

    @Autowired
    ShopClient api;

    @Autowired
    PaymentFixtures fixtures;

    @Autowired
    JobDriver driver;

    @Autowired
    RealLedger.App ledger;

    @Autowired
    FakeBankServer.Bank bank;

    @Autowired
    TestClock clock;

    long account;
    Shop shop;

    @BeforeEach
    void newShop() throws Exception {
        account = ledger.newAccount();
        shop = fixtures.newShop(null, account);
    }

    @Test
    void T1_tenCapturesMakeOneChargeAndOneLedgerEntry() {
        String id = api.authorised(shop);
        Race.run(10, i -> api.act(shop, id, "capture", "k"));
        driver.runDue(id);
        assertThat(bank.counts(id).charged()).isEqualTo(1);
        assertThat(ledger.entries(account)).containsExactly(49_900L);
    }

    @Test
    void aRefundTakesTheMoneyOutAgain() {
        String id = api.captured(shop);
        api.act(shop, id, "refund", "r");
        driver.runDue(id);
        assertThat(ledger.entries(account)).containsExactly(49_900L, -49_900L);
    }

    @Test
    void T6_ledgerFrozenForFiveMinutesThenItCatchesUp() {
        List<String> ids = new ArrayList<>();
        ledger.freeze();
        try {
            for (int i = 0; i < 2; i++) {
                ids.add(api.captured(shop));
            }
            // About five minutes of growing waits: 1 + 2 + 4 + ... + 60 + 60 + 60 seconds.
            for (int i = 0; i < 10; i++) {
                ids.forEach(id -> driver.runNext(id, "LEDGER_CAPTURE"));
            }
            assertThat(ids)
                    .allMatch(id -> driver.one(id, "LEDGER_CAPTURE").status().equals("READY"));
        } finally {
            ledger.unfreeze();
        }
        clock.advance(Duration.ofSeconds(75));
        ids.forEach(driver::runDue);
        // The frozen ledger may have received some of those tries. Its key check keeps one entry each.
        assertThat(ledger.entries(account)).containsExactly(49_900L, 49_900L);
    }

    @Test
    void anAccountThatDoesNotExistStartsTheSaga() {
        Shop broken = fixtures.newShop(null, 999_999_999);
        String id = api.captured(broken);
        driver.runDue(id);
        assertThat(api.read(broken, id).state()).isEqualTo("REFUNDED");
        assertThat(bank.counts(id).refunded()).isEqualTo(1);
    }
}
