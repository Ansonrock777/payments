package io.github.ansonrock777.payments.ratelimit;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.ansonrock777.payments.support.IntegrationTest;
import io.github.ansonrock777.payments.support.PaymentFixtures;
import io.github.ansonrock777.payments.support.PaymentFixtures.Shop;
import io.github.ansonrock777.payments.support.Race;
import io.github.ansonrock777.payments.support.ShopClient;
import io.github.ansonrock777.payments.support.ShopClient.Answer;
import io.github.ansonrock777.payments.support.TestClock;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;

@IntegrationTest
class ShopLimitsTest {

    private static final String PAY =
            "{\"amountPaise\": 49900, \"customerToken\": \"tok_ok\", \"reference\": \"order-118\"}";

    @Autowired
    ShopClient api;

    @Autowired
    PaymentFixtures fixtures;

    @Autowired
    TestClock clock;

    @Value("${payments.rate-limit.burst}")
    int burst;

    @Value("${payments.rate-limit.per-second}")
    int perSecond;

    /** T8, E33: thread 0 is a well-behaved shop, all others belong to the shop that floods us. */
    @Test
    void T8_aShopThatFloodsUsGets429AndOthersAreFine() {
        Shop loud = fixtures.newShop();
        Shop quiet = fixtures.newShop();
        String loudPayment = api.authorised(loud);
        String quietPayment = api.authorised(quiet);

        long start = System.nanoTime();
        var outcomes = Race.run(9, thread -> {
            List<Answer> answers = new ArrayList<>();
            for (int i = 0; i < (thread == 0 ? 30 : 60); i++) {
                answers.add(thread == 0 ? api.read(quiet, quietPayment) : api.read(loud, loudPayment));
            }
            return answers;
        });
        double seconds = (System.nanoTime() - start) / 1e9;

        assertThat(outcomes).allMatch(Race.Outcome::ok);
        assertThat(outcomes.getFirst().value()).allMatch(a -> a.status() == 200);
        List<Answer> loudAnswers =
                outcomes.stream().skip(1).flatMap(o -> o.value().stream()).toList();
        assertThat(loudAnswers).allMatch(a -> a.status() == 200 || a.status() == 429);
        assertThat(loudAnswers.stream().filter(a -> a.status() == 200).count())
                .isBetween((long) burst - 1, (long) (burst + perSecond * (seconds + 1)));
        assertThat(loudAnswers)
                .filteredOn(a -> a.status() == 429)
                .isNotEmpty()
                .allMatch(a -> "1".equals(a.retryAfter()));
    }

    /** A 429 comes before the Idempotency-Key is stored, so the shop can use the same key again. */
    @Test
    void afterThePauseTheSameKeyWorks() {
        Shop shop = fixtures.newShop();
        Answer answer;
        int n = 0;
        do {
            answer = api.pay(shop, "k-" + ++n, "{}"); // a 400 costs a token too
        } while (answer.status() == 400 && n < 1_000);
        assertThat(answer.status()).isEqualTo(429);
        clock.advance(Duration.ofSeconds(1));
        assertThat(api.pay(shop, "k-" + n, PAY).status()).isEqualTo(201);
    }
}
