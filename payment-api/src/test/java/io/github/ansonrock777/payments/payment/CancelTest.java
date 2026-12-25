package io.github.ansonrock777.payments.payment;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.ansonrock777.payments.support.FakeBankServer;
import io.github.ansonrock777.payments.support.FakeBankServer.Counts;
import io.github.ansonrock777.payments.support.IntegrationTest;
import io.github.ansonrock777.payments.support.PaymentFixtures;
import io.github.ansonrock777.payments.support.PaymentFixtures.Shop;
import io.github.ansonrock777.payments.support.Race;
import io.github.ansonrock777.payments.support.ShopClient;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

@IntegrationTest
class CancelTest {

    @Autowired
    ShopClient api;

    @Autowired
    PaymentFixtures fixtures;

    @Autowired
    FakeBankServer.Bank bank;

    Shop shop;

    @BeforeEach
    void newShop() {
        shop = fixtures.newShop();
    }

    @Test
    void aCancelledPaymentIsLetGoOnceAndCannotBeCaptured() {
        String id = api.authorised(shop);
        assertThat(api.act(shop, id, "cancel", "k").state()).isEqualTo("VOIDED");
        assertThat(api.act(shop, id, "cancel", "k").replayed()).isTrue();
        assertThat(api.act(shop, id, "capture", "c").status()).isEqualTo(409);
        assertThat(bank.counts(id)).isEqualTo(new Counts(1, 0, 0, 1));
    }

    @Test
    void aCapturedPaymentMustBeRefundedNotCancelled() {
        String id = api.captured(shop);
        assertThat(api.act(shop, id, "cancel", "k").status()).isEqualTo(409);
        assertThat(bank.counts(id).voided()).isZero();
    }

    /** E43 */
    @Test
    void aCancelAndACaptureAtOnceNeverBothHappen() {
        String id = api.authorised(shop);
        String[] actions = {"capture", "cancel"};
        var outcomes = Race.run(2, i -> api.act(shop, id, actions[i], "k" + i));
        assertThat(outcomes).extracting(o -> o.value().status()).containsExactlyInAnyOrder(200, 409);
        Counts counts = bank.counts(id);
        assertThat(counts.charged() + counts.voided()).isEqualTo(1);
    }
}
