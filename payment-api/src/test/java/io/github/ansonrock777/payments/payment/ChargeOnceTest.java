package io.github.ansonrock777.payments.payment;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.ansonrock777.payments.support.FakeBankServer;
import io.github.ansonrock777.payments.support.IntegrationTest;
import io.github.ansonrock777.payments.support.PaymentFixtures;
import io.github.ansonrock777.payments.support.PaymentFixtures.Shop;
import io.github.ansonrock777.payments.support.Race;
import io.github.ansonrock777.payments.support.ShopClient;
import io.github.ansonrock777.payments.support.ShopClient.Answer;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

/** The promise of the whole project: the customer is charged once. Counted at the bank, not in our tables. */
@IntegrationTest
class ChargeOnceTest {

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
    void T1_sameCaptureTenTimesInARowChargesOnce() {
        String id = api.authorised(shop);
        List<Answer> answers = new ArrayList<>();
        for (int i = 0; i < 10; i++) {
            answers.add(api.act(shop, id, "capture", "k"));
        }
        assertThat(bank.counts(id).charged()).isEqualTo(1);
        assertThat(answers).allMatch(a -> a.status() == 200 && a.state().equals("CAPTURED"));
        assertThat(answers).filteredOn(Answer::replayed).hasSize(9);
    }

    @Test
    void T1_sameCaptureTenTimesAtOnceChargesOnce() {
        String id = api.authorised(shop);
        var outcomes = Race.run(10, i -> api.act(shop, id, "capture", "k"));
        assertThat(bank.counts(id).charged()).isEqualTo(1);
        assertThat(outcomes).allMatch(Race.Outcome::ok);
        // One does the work. The others get its saved answer, or "not finished yet, ask again".
        assertThat(outcomes)
                .filteredOn(o -> o.value().status() == 200 && !o.value().replayed())
                .hasSize(1);
        assertThat(outcomes)
                .allMatch(o -> o.value().status() == 200 || "1".equals(o.value().retryAfter()));
        assertThat(api.act(shop, id, "capture", "k").state()).isEqualTo("CAPTURED");
    }

    @Test
    void T2_twoCapturesWithDifferentKeysAtOnceOneWins() {
        String id = api.authorised(shop);
        var outcomes = Race.run(2, i -> api.act(shop, id, "capture", "k" + i));
        assertThat(bank.counts(id).charged()).isEqualTo(1);
        assertThat(outcomes).extracting(o -> o.value().status()).containsExactlyInAnyOrder(200, 409);
    }

    /** E18: even if every key were forgotten, the state of the payment still says no. */
    @Test
    void aNewKeyCannotCaptureAgain() {
        String id = api.captured(shop);
        assertThat(api.act(shop, id, "capture", ShopClient.newKey()).status()).isEqualTo(409);
        assertThat(bank.counts(id).charged()).isEqualTo(1);
    }

    /** E08 */
    @Test
    void aCaptureAndARefundAtOnceNeverRefundMoneyThatWasNotTaken() {
        String id = api.authorised(shop);
        String[] actions = {"capture", "refund"};
        var outcomes = Race.run(2, i -> api.act(shop, id, actions[i], "k" + i));
        assertThat(outcomes.get(0).value().state()).isEqualTo("CAPTURED");
        // The refund came too early (409) or just after the capture (200). Nothing in between.
        boolean refunded = outcomes.get(1).value().status() == 200;
        assertThat(outcomes.get(1).value().status()).isIn(200, 409);
        assertThat(bank.counts(id).charged()).isEqualTo(1);
        assertThat(bank.counts(id).refunded()).isEqualTo(refunded ? 1 : 0);
    }

    /** E31: twelve captures wait for a slow bank, and we only have ten database connections. */
    @Test
    void aSlowBankDoesNotUseUpTheDatabaseConnections() throws Exception {
        List<String> ids = new ArrayList<>();
        List<CompletableFuture<Answer>> waiting = new ArrayList<>();
        for (int i = 0; i < 12; i++) {
            String id = api.authorised(shop);
            ids.add(id);
            bank.plan(id + ":capture", "DO_THEN_HOLD");
        }
        try (var threads = java.util.concurrent.Executors.newFixedThreadPool(12)) {
            for (String id : ids) {
                waiting.add(CompletableFuture.supplyAsync(() -> api.act(shop, id, "capture", id), threads));
            }
            ids.forEach(bank::waitUntilCharged);
            // All twelve are at the bank now. Somebody else can still read and pay.
            assertThat(api.read(shop, ids.getFirst()).state()).isEqualTo("CAPTURING");
            assertThat(api.pay(shop, "tok_ok").status()).isEqualTo(201);
            assertThat(waiting).noneMatch(CompletableFuture::isDone);
            ids.forEach(id -> bank.release(id + ":capture"));
            for (var answer : waiting) {
                assertThat(answer.get(10, TimeUnit.SECONDS).state()).isEqualTo("CAPTURED");
            }
        }
    }
}
