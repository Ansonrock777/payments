package io.github.ansonrock777.payments.payment;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.ansonrock777.payments.support.FakeBankServer;
import io.github.ansonrock777.payments.support.FakeBankServer.Counts;
import io.github.ansonrock777.payments.support.IntegrationTest;
import io.github.ansonrock777.payments.support.JobDriver;
import io.github.ansonrock777.payments.support.PaymentFixtures;
import io.github.ansonrock777.payments.support.PaymentFixtures.Shop;
import io.github.ansonrock777.payments.support.Race;
import io.github.ansonrock777.payments.support.ShopClient;
import io.github.ansonrock777.payments.support.TestClock;
import java.time.Duration;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

/** Money that was held but never captured is let go after 7 days. */
@IntegrationTest
class ExpiryTest {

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

    @Test
    void aForgottenPaymentIsLetGoAfterSevenDaysAndNotBefore() {
        String id = api.authorised(shop);
        clock.advance(Duration.ofDays(7).minusMinutes(1));
        driver.runDue(id);
        assertThat(api.read(shop, id).state()).isEqualTo("AUTHORISED");
        clock.advance(Duration.ofMinutes(2));
        driver.runDue(id);
        assertThat(api.read(shop, id).state()).isEqualTo("VOIDED");
        assertThat(bank.counts(id)).isEqualTo(new Counts(1, 0, 0, 1));
    }

    @Test
    void aCapturedPaymentIsLeftAlone() {
        String id = api.captured(shop);
        clock.advance(Duration.ofDays(8));
        driver.runDue(id);
        assertThat(driver.one(id, "EXPIRE_HOLD").status()).isEqualTo("DONE");
        assertThat(api.read(shop, id).state()).isEqualTo("CAPTURED");
        assertThat(bank.counts(id).voided()).isZero();
    }

    /** E44 */
    @Test
    void theLastMomentCaptureAndTheExpiryNeverBothHappen() {
        for (int round = 0; round < 5; round++) {
            String id = api.authorised(shop);
            clock.advance(Duration.ofDays(8));
            Race.run(2, i -> {
                if (i == 0) {
                    api.act(shop, id, "capture", "k");
                } else {
                    driver.runNext(id, "EXPIRE_HOLD");
                }
                return null;
            });
            Counts counts = bank.counts(id);
            assertThat(counts.charged() + counts.voided()).isEqualTo(1);
            assertThat(api.read(shop, id).state()).isEqualTo(counts.charged() == 1 ? "CAPTURED" : "VOIDED");
        }
    }
}
