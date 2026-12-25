package io.github.ansonrock777.payments.job;

import static io.github.ansonrock777.payments.support.PaymentFixtures.STAFF;
import static io.github.ansonrock777.payments.support.PaymentFixtures.STAFF_PASSWORD;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.httpBasic;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import io.github.ansonrock777.payments.support.IntegrationTest;
import io.github.ansonrock777.payments.support.JobDriver;
import io.github.ansonrock777.payments.support.PaymentFixtures;
import io.github.ansonrock777.payments.support.Race;
import io.github.ansonrock777.payments.support.ShopClient;
import io.github.ansonrock777.payments.support.Stubs;
import io.github.ansonrock777.payments.support.TestClock;
import java.time.Duration;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.IllegalTransactionStateException;

@IntegrationTest
class JobWorkerTest {

    @Autowired
    ShopClient api;

    @Autowired
    PaymentFixtures fixtures;

    @Autowired
    JobDriver driver;

    @Autowired
    JobRepository jobs;

    @Autowired
    JobWorker worker;

    @Autowired
    TestClock clock;

    @Autowired
    Stubs.Ledger ledger;

    @AfterEach
    void heal() {
        ledger.heal();
    }

    private long ledgerJob(String paymentId) {
        return driver.one(paymentId, "LEDGER_CAPTURE").id();
    }

    @Test
    void manyWorkersWantOneJobAndOneGetsIt() {
        for (int round = 0; round < 10; round++) {
            long id = ledgerJob(api.captured(fixtures.newShop()));
            var claims = Race.run(8, i -> jobs.claim(id, clock.instant(), Duration.ofMinutes(1)));
            assertThat(claims).allMatch(Race.Outcome::ok);
            assertThat(claims).filteredOn(c -> c.value().isPresent()).hasSize(1);
        }
    }

    /** E22: worker 1 falls asleep, worker 2 takes over and finishes, then worker 1 wakes up. */
    @Test
    void aWorkerThatLostItsLeaseCannotChangeTheResult() {
        String payment = api.captured(fixtures.newShop());
        long id = ledgerJob(payment);
        Job first = driver.claim(id, Duration.ofMinutes(1));
        assertThat(worker.run(id)).isFalse();

        clock.advance(Duration.ofMinutes(2));
        assertThat(worker.run(id)).isTrue();
        assertThat(driver.one(payment, "LEDGER_CAPTURE").status()).isEqualTo("DONE");

        assertThat(jobs.finish(first, "DEAD", "I am late", clock.instant())).isFalse();
        assertThat(jobs.retryAt(first, clock.instant(), "I am late")).isFalse();
        assertThat(driver.one(payment, "LEDGER_CAPTURE").status()).isEqualTo("DONE");
        assertThat(ledger.entries(payment)).containsExactly("/deposits");
    }

    /** E23 */
    @Test
    void aLeaseShorterThanTwoSlowCallsStopsTheStart() {
        Duration connect = Duration.ofSeconds(2);
        Duration read = Duration.ofSeconds(5);
        assertThat(JobWorker.checkedLease(Duration.ofSeconds(15), connect, read))
                .hasSeconds(15);
        assertThatThrownBy(() -> JobWorker.checkedLease(Duration.ofSeconds(14), connect, read))
                .isInstanceOf(IllegalStateException.class);
    }

    /** E24 */
    @Test
    void aJobThatAlwaysFailsDoesNotStopTheOthers() {
        String unlucky = api.captured(fixtures.newShop());
        ledger.next(500);
        driver.runDue(unlucky);
        ledger.heal();
        String lucky = api.captured(fixtures.newShop());
        driver.runDue(lucky);
        assertThat(driver.one(unlucky, "LEDGER_CAPTURE").toString()).isEqualTo("LEDGER_CAPTURE READY");
        assertThat(driver.one(lucky, "LEDGER_CAPTURE").toString()).isEqualTo("LEDGER_CAPTURE DONE");
    }

    @Test
    void aJobCannotBeSavedWithoutItsChange() {
        assertThatThrownBy(() -> jobs.add(JobType.WEBHOOK, null, "x", clock.instant(), "{}"))
                .isInstanceOf(IllegalTransactionStateException.class);
    }

    @Test
    void onlyDeadJobsCanBeRetriedByStaff(@Autowired MockMvc mvc) throws Exception {
        long id = ledgerJob(api.captured(fixtures.newShop()));
        mvc.perform(post("/jobs/" + id + "/retry").with(httpBasic(STAFF, STAFF_PASSWORD)))
                .andExpect(status().isConflict());
        mvc.perform(post("/jobs/999999999/retry").with(httpBasic(STAFF, STAFF_PASSWORD)))
                .andExpect(status().isNotFound());
    }
}
