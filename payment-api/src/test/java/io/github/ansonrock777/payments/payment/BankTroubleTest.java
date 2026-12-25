package io.github.ansonrock777.payments.payment;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.ansonrock777.payments.support.FakeBankServer;
import io.github.ansonrock777.payments.support.FakeBankServer.Counts;
import io.github.ansonrock777.payments.support.IntegrationTest;
import io.github.ansonrock777.payments.support.JobDriver;
import io.github.ansonrock777.payments.support.PaymentFixtures;
import io.github.ansonrock777.payments.support.PaymentFixtures.Shop;
import io.github.ansonrock777.payments.support.ShopClient;
import io.github.ansonrock777.payments.support.ShopClient.Answer;
import io.github.ansonrock777.payments.support.TestClock;
import java.time.Duration;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.simple.JdbcClient;

/** Everything that can go wrong between us and the bank. */
@IntegrationTest
class BankTroubleTest {

    @Autowired
    JobDriver driver;

    @Autowired
    ShopClient api;

    @Autowired
    PaymentFixtures fixtures;

    @Autowired
    FakeBankServer.Bank bank;

    @Autowired
    PaymentRecovery recovery;

    @Autowired
    PaymentRepository payments;

    @Autowired
    JdbcClient jdbc;

    Shop shop;

    @BeforeEach
    void newShop() {
        shop = fixtures.newShop();
    }

    private long internalId(String id) {
        return payments.find(shop.id(), id).orElseThrow().id();
    }

    private String lastCause(String id) {
        return jdbc.sql("SELECT cause FROM payment_history WHERE payment_id = :id ORDER BY id DESC LIMIT 1")
                .param("id", internalId(id))
                .query(String.class)
                .single();
    }

    /** T3 with a timeout, E04 with an answer that breaks off. Either way the customer HAS been charged. */
    @ParameterizedTest
    @ValueSource(strings = {"DO_THEN_TIMEOUT", "DO_THEN_CUT"})
    void T3_chargedButNoAnswerEndsCapturedAndChargedOnce(String fault) {
        String id = api.authorised(shop);
        bank.plan(id + ":capture", fault);

        Answer first = api.act(shop, id, "capture", "k");
        assertThat(first.status()).isEqualTo(202);
        assertThat(first.state()).isEqualTo("CAPTURING");

        // E15: "we do not know yet" was not saved as the final answer.
        Answer tooEarly = api.act(shop, id, "capture", "k");
        assertThat(tooEarly.status()).isEqualTo(409);
        assertThat(tooEarly.retryAfter()).isEqualTo("1");

        assertThat(recovery.recover(internalId(id))).isTrue();
        assertThat(lastCause(id)).isEqualTo("RECOVERY");

        // E17: recovery finished the key too, not only the payment.
        Answer later = api.act(shop, id, "capture", "k");
        assertThat(later.status()).isEqualTo(200);
        assertThat(later.replayed()).isTrue();
        assertThat(later.state()).isEqualTo("CAPTURED");
        assertThat(bank.counts(id).charged()).isEqualTo(1);
    }

    /** E09: the bank never got the request, so asking for its status gives 404. That is not a refusal. */
    @ParameterizedTest
    @ValueSource(strings = {"TIMEOUT", "ERROR"})
    void aRequestTheBankNeverSawIsSentAgain(String fault) {
        String id = api.authorised(shop);
        bank.plan(id + ":capture", fault);
        assertThat(api.act(shop, id, "capture", "k").status()).isEqualTo(202);
        assertThat(bank.counts(id).charged()).isZero();

        recovery.recover(internalId(id));
        assertThat(api.read(shop, id).state()).isEqualTo("CAPTURED");
        assertThat(bank.counts(id).charged()).isEqualTo(1);
    }

    @Test
    void whileTheBankStaysBrokenThePaymentKeepsWaiting() {
        String id = api.authorised(shop);
        bank.plan(id + ":capture", "ERROR");
        bank.plan(id + ":capture", "ERROR");
        api.act(shop, id, "capture", "k");
        assertThat(recovery.recover(internalId(id))).isFalse();
        assertThat(api.read(shop, id).state()).isEqualTo("CAPTURING");
        assertThat(recovery.recover(internalId(id))).isTrue();
        assertThat(api.read(shop, id).state()).isEqualTo("CAPTURED");
    }

    /** E06: the first request is slow, not dead. Recovery overtakes it, and both must agree. */
    @Test
    void recoveryMayOvertakeARequestThatIsStillWaiting() throws Exception {
        String id = api.authorised(shop);
        bank.plan(id + ":capture", "DO_THEN_HOLD");
        CompletableFuture<Answer> slow = CompletableFuture.supplyAsync(() -> api.act(shop, id, "capture", "k"));
        bank.waitUntilCharged(id);
        assertThat(recovery.recover(internalId(id))).isTrue();
        bank.release(id + ":capture");

        Answer answer = slow.get(10, TimeUnit.SECONDS);
        assertThat(answer.status()).isEqualTo(200);
        assertThat(answer.state()).isEqualTo("CAPTURED");
        assertThat(bank.counts(id).charged()).isEqualTo(1);
        assertThat(fixtures.history(internalId(id)))
                .filteredOn(h -> h.equals("CAPTURING>CAPTURED"))
                .hasSize(1);
        assertThat(lastCause(id)).isEqualTo("RECOVERY");
    }

    @Test
    void aDeclinedCardFailsThePaymentAndSaysWhy() {
        Answer answer = api.pay(shop, "tok_declined");
        assertThat(answer.status()).isEqualTo(201);
        assertThat(answer.state()).isEqualTo("FAILED");
        assertThat(answer.field("failureReason")).isEqualTo("declined by the bank");
        assertThat(api.act(shop, answer.id(), "capture", "k").status()).isEqualTo(409);
    }

    @Test
    void anApprovalWithoutAnAnswerIsRecoveredToo() {
        Answer answer = api.pay(shop, "tok_fault_do_then_cut");
        assertThat(answer.status()).isEqualTo(202);
        recovery.recover(internalId(answer.id()));
        assertThat(api.read(shop, answer.id()).state()).isEqualTo("AUTHORISED");
        assertThat(api.act(shop, answer.id(), "capture", "k").state()).isEqualTo("CAPTURED");
        assertThat(bank.counts(answer.id())).isEqualTo(new Counts(1, 1, 0, 0));
    }

    /** E10: the second try needs a new bank key, or the bank would only repeat its refusal. */
    @ParameterizedTest
    @ValueSource(strings = {"refund", "cancel"})
    void aRefusedTryCanBeTriedAgain(String action) {
        boolean refund = action.equals("refund");
        String id = refund ? api.captured(shop) : api.authorised(shop);
        bank.plan(id + (refund ? ":refund:1" : ":void:1"), "REFUSE");

        Answer refused = api.act(shop, id, action, "k1");
        assertThat(refused.state()).isEqualTo(refund ? "CAPTURED" : "AUTHORISED");
        assertThat(refused.field("failureReason")).isEqualTo("declined by the bank");

        Answer second = api.act(shop, id, action, "k2");
        assertThat(second.state()).isEqualTo(refund ? "REFUNDED" : "VOIDED");
        assertThat(second.field("failureReason")).isNull();
        Counts counts = bank.counts(id);
        assertThat(refund ? counts.refunded() : counts.voided()).isEqualTo(1);
    }

    /** News about try 1 arrives while try 2 is running. It must change nothing. */
    @Test
    void lateNewsAboutAnOldTryIsIgnored(@Autowired PaymentFinisher finisher) {
        String id = api.captured(shop);
        bank.plan(id + ":refund:1", "REFUSE");
        api.act(shop, id, "refund", "k1");
        bank.plan(id + ":refund:2", "ERROR");
        api.act(shop, id, "refund", "k2");

        Payment waiting = payments.find(shop.id(), id).orElseThrow();
        var oldKey = new io.github.ansonrock777.payments.payment.algorithm.BankKey(
                id, io.github.ansonrock777.payments.payment.algorithm.BankOperation.REFUND, 1);
        var refusal = new io.github.ansonrock777.payments.bank.BankAnswer.Known(false, null, null, "old news");
        assertThat(finisher.finish(waiting.id(), oldKey, refusal, Cause.CALLBACK))
                .isFalse();
        assertThat(api.read(shop, id).state()).isEqualTo("REFUNDING");
    }

    /** The job is saved before the bank is asked, so it is there even if we die during the call. */
    @Test
    void recoveryAsksOnlyWhenThePaymentHasWaitedLongEnough(@Autowired JobDriver driver, @Autowired TestClock clock) {
        String id = api.authorised(shop);
        bank.plan(id + ":capture", "ERROR");
        api.act(shop, id, "capture", "k");
        driver.runDue(id);
        assertThat(api.read(shop, id).state()).isEqualTo("CAPTURING");
        clock.advance(Duration.ofSeconds(11));
        driver.runDue(id);
        assertThat(api.read(shop, id).state()).isEqualTo("CAPTURED");
    }

    /** E50 */
    @Test
    void whileWeWaitExactlyOneJobAsksTheBank() {
        String id = api.authorised(shop);
        assertThat(driver.one(id, "CHECK_BANK").status())
                .as("the approval is answered")
                .isEqualTo("CANCELLED");
        bank.plan(id + ":capture", "TIMEOUT");
        assertThat(api.act(shop, id, "capture", "k").state()).isEqualTo("CAPTURING");
        assertThat(driver.of(id).stream()
                        .filter(job ->
                                job.type().equals("CHECK_BANK") && job.status().equals("READY")))
                .hasSize(1);
    }
}
