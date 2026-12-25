package io.github.ansonrock777.payments.payment;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.ansonrock777.payments.common.Crypto;
import io.github.ansonrock777.payments.support.FakeBankServer;
import io.github.ansonrock777.payments.support.IntegrationTest;
import io.github.ansonrock777.payments.support.PaymentFixtures;
import io.github.ansonrock777.payments.support.PaymentFixtures.Shop;
import io.github.ansonrock777.payments.support.PostgresTestDatabase;
import io.github.ansonrock777.payments.support.ShopClient;
import io.github.ansonrock777.payments.support.ShopClient.Answer;
import java.sql.Connection;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.testcontainers.postgresql.PostgreSQLContainer;

@IntegrationTest
class IdempotencyTest {

    private static final String ORDER =
            "{\"amountPaise\": 100, \"customerToken\": \"tok_ok\", \"reference\": \"order-1\"}";

    @Autowired
    ShopClient api;

    @Autowired
    PaymentFixtures fixtures;

    @Autowired
    FakeBankServer.Bank bank;

    @Autowired
    JdbcClient jdbc;

    @Autowired
    PostgreSQLContainer postgres;

    Shop shop;

    @BeforeEach
    void newShop() {
        shop = fixtures.newShop();
    }

    @Test
    void aRepeatGetsExactlyTheSameBytesAgain() {
        Answer first = api.pay(shop, "k", ORDER);
        Answer again = api.pay(shop, "k", ORDER);
        assertThat(first.status()).isEqualTo(201);
        assertThat(again.status()).isEqualTo(200);
        assertThat(again.replayed()).isTrue();
        assertThat(again.body()).isEqualTo(first.body());
        assertThat(bank.counts(first.id()).authorised()).isEqualTo(1);
    }

    /** E11 */
    @Test
    void theSameKeyWithAnotherAmountIsRefused() {
        api.pay(shop, "k", ORDER);
        assertThat(api.pay(shop, "k", ORDER.replace("100", "200")).status()).isEqualTo(409);
    }

    /** E12 */
    @Test
    void fieldOrderAndSpacesDoNotMatter() {
        Answer first = api.pay(shop, "k", ORDER);
        Answer again =
                api.pay(shop, "k", "{\"reference\":\"order-1\",   \"customerToken\":\"tok_ok\",\n\"amountPaise\":100}");
        assertThat(again.replayed()).isTrue();
        assertThat(again.id()).isEqualTo(first.id());
    }

    /** E13 */
    @Test
    void aKeyUsedForACaptureCannotBeUsedForARefund() {
        String id = api.authorised(shop);
        assertThat(api.act(shop, id, "capture", "k").status()).isEqualTo(200);
        assertThat(api.act(shop, id, "refund", "k").status()).isEqualTo(409);
        assertThat(bank.counts(id).refunded()).isZero();
    }

    /** E14: first a bad body, then a move that is not possible yet. The key must stay free both times. */
    @Test
    void aRefusedRequestDoesNotUseUpTheKey() {
        assertThat(api.pay(shop, "k", ORDER.replace("100", "0")).status()).isEqualTo(400);
        assertThat(api.pay(shop, "k", ORDER).status()).isEqualTo(201);

        String id = api.authorised(shop);
        assertThat(api.act(shop, id, "refund", "r").status()).isEqualTo(409);
        api.act(shop, id, "capture", "c");
        assertThat(api.act(shop, id, "refund", "r").state()).isEqualTo("REFUNDED");
    }

    @Test
    void twoShopsMayUseTheSameKey() {
        Answer first = api.pay(shop, "k", ORDER);
        Answer other = api.pay(fixtures.newShop(), "k", ORDER);
        assertThat(other.status()).isEqualTo(201);
        assertThat(other.id()).isNotEqualTo(first.id());
    }

    @ParameterizedTest
    @ValueSource(strings = {"", " ", "a\tb"})
    void aKeyThatIsEmptyOrInvisibleIsRefused(String key) {
        assertThat(api.pay(shop, key, ORDER).status()).isEqualTo(400);
    }

    /**
     * E16. Another request has inserted the key but not committed. Ours has to wait for it. If the other
     * one commits, ours must notice the key; if it rolls back, ours must go ahead.
     */
    @ParameterizedTest
    @ValueSource(booleans = {true, false})
    void aRequestThatBumpsIntoAnUnfinishedInsertWaitsAndThenDecides(boolean otherCommits) throws Exception {
        String hash = Crypto.sha256Hex("AUTHORISE|100|tok_ok|order-1");
        try (Connection other = PostgresTestDatabase.connectAsApp(postgres)) {
            other.setAutoCommit(false);
            try (var insert = other.prepareStatement(
                    "INSERT INTO idempotency_keys (merchant_id, key, operation, request_hash, payment_id) VALUES (?, 'k', 'AUTHORISE', ?, ?)")) {
                insert.setLong(1, shop.id());
                insert.setString(2, hash);
                insert.setLong(3, fixtures.newPayment(shop).id());
                insert.executeUpdate();
            }
            CompletableFuture<Answer> ours = CompletableFuture.supplyAsync(() -> api.pay(shop, "k", ORDER));
            waitUntilSomebodyIsBlocked();
            assertThat(ours).isNotDone();
            if (otherCommits) {
                other.commit();
            } else {
                other.rollback();
            }
            Answer answer = ours.get(10, TimeUnit.SECONDS);
            assertThat(answer.status()).isEqualTo(otherCommits ? 409 : 201);
            assertThat(answer.retryAfter()).isEqualTo(otherCommits ? "1" : null);
        }
    }

    private void waitUntilSomebodyIsBlocked() throws InterruptedException {
        for (int i = 0; i < 200; i++) {
            if (jdbc.sql("SELECT count(*) FROM pg_locks WHERE NOT granted")
                            .query(Integer.class)
                            .single()
                    > 0) {
                return;
            }
            Thread.sleep(20);
        }
        throw new AssertionError("nobody is waiting for a lock");
    }
}
