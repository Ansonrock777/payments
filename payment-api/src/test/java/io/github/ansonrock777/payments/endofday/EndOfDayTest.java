package io.github.ansonrock777.payments.endofday;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.httpBasic;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import io.github.ansonrock777.payments.job.JobWorker;
import io.github.ansonrock777.payments.support.IntegrationTest;
import io.github.ansonrock777.payments.support.PaymentFixtures;
import io.github.ansonrock777.payments.support.PaymentFixtures.Shop;
import io.github.ansonrock777.payments.support.ShopClient;
import io.github.ansonrock777.payments.support.Stubs;
import io.github.ansonrock777.payments.support.TestClock;
import java.time.Duration;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.web.servlet.MockMvc;

/** Every test has its own day in the past. T10 in RealLedgerDayTest runs the chain against the real ledger. */
@IntegrationTest
class EndOfDayTest {

    private static final String HEADER = "bank_line_id,value_date,amount_paise,reference,description\n";

    @Autowired
    MockMvc mvc;

    @Autowired
    EndOfDay endOfDay;

    @Autowired
    BankDays days;

    @Autowired
    JobWorker worker;

    @Autowired
    JdbcClient jdbc;

    @Autowired
    TestClock clock;

    @Autowired
    Stubs.Ledger ledger;

    @Autowired
    ShopClient api;

    @Autowired
    PaymentFixtures fixtures;

    @AfterEach
    void heal() {
        ledger.heal();
        clock.reset();
    }

    private int start(LocalDate day) throws Exception {
        return mvc.perform(post("/admin/bank-days/" + day)
                        .with(httpBasic(PaymentFixtures.STAFF, PaymentFixtures.STAFF_PASSWORD)))
                .andReturn()
                .getResponse()
                .getStatus();
    }

    /** Runs the first job of the chain that can run. The order in which we ask must not matter, so: last first. */
    private void runOne(LocalDate day) {
        for (long id : jdbc.sql("SELECT id FROM jobs WHERE dedupe_key LIKE :key ORDER BY id DESC")
                .param("key", "day:" + day + ":%")
                .query(Long.class)
                .list()) {
            if (worker.run(id)) {
                return;
            }
        }
        throw new AssertionError("no job could run");
    }

    private List<String> chain(LocalDate day) {
        return jdbc.sql("SELECT type || ' ' || status FROM jobs WHERE dedupe_key LIKE :key ORDER BY id")
                .param("key", "day:" + day + ":%")
                .query(String.class)
                .list();
    }

    private void bankSends(LocalDate day, String rows) {
        jdbc.sql("UPDATE bank_days SET file = :file WHERE day = :day")
                .param("file", HEADER + rows)
                .param("day", day)
                .update();
    }

    @Test
    void theStepsRunInOrderAndTheResultIsKept() throws Exception {
        LocalDate day = LocalDate.of(2020, 1, 1);
        assertThat(start(day)).isEqualTo(200);
        assertThat(start(day)).as("asking twice changes nothing").isEqualTo(200);
        assertThat(chain(day)).containsExactly("FETCH_STATEMENT READY", "UPLOAD_STATEMENT READY", "RECONCILE READY");
        runOne(day);
        assertThat(chain(day)).containsExactly("FETCH_STATEMENT DONE", "UPLOAD_STATEMENT READY", "RECONCILE READY");
        bankSends(day, "B1,2020-01-01,500,B1,Capture\n");
        runOne(day);
        assertThat(ledger.uploads().getLast()).contains("B1,2020-01-01,500,B1,Capture");
        runOne(day);
        assertThat(chain(day)).containsExactly("FETCH_STATEMENT DONE", "UPLOAD_STATEMENT DONE", "RECONCILE DONE");
        assertThat(days.get(day)).isEqualTo(new BankDays.BankDay(day, Stubs.Ledger.STATEMENT, 1, 0, 0));
    }

    @Test
    void aDayWithoutMovementsIsNotUploaded() throws Exception {
        LocalDate day = LocalDate.of(2020, 1, 2);
        int uploads = ledger.uploads().size();
        start(day);
        runOne(day);
        runOne(day);
        runOne(day);
        assertThat(ledger.uploads()).hasSize(uploads);
        assertThat(days.get(day)).isEqualTo(new BankDays.BankDay(day, null, 0, 0, 0));
    }

    /** E48: the ledger knows the file (409), but we never saved its number. */
    @Test
    void aLostStatementNumberNeedsAPerson() throws Exception {
        LocalDate day = LocalDate.of(2020, 1, 3);
        start(day);
        runOne(day);
        bankSends(day, "B3,2020-01-03,500,B3,Capture\n");
        ledger.next(409);
        runOne(day);
        assertThat(chain(day)).containsExactly("FETCH_STATEMENT DONE", "UPLOAD_STATEMENT DEAD", "RECONCILE READY");
        assertThat(jdbc.sql("SELECT last_error FROM jobs WHERE dedupe_key = :key")
                        .param("key", "day:" + day + ":upload")
                        .query(String.class)
                        .single())
                .contains("its number was lost");
    }

    /** E49 */
    @Test
    void entriesThatAreOnlyLateAreWaitedFor() throws Exception {
        LocalDate day = LocalDate.of(2020, 1, 4);
        long late = jdbc.sql("""
                        INSERT INTO jobs (type, dedupe_key, run_at, created_at)
                        VALUES ('LEDGER_CAPTURE', 'late-entry', '2100-01-01Z', '2020-01-04T18:29:00Z') RETURNING id
                        """).query(Long.class).single();
        try {
            start(day);
            runOne(day);
            bankSends(day, "B4,2020-01-04,500,B4,Capture\n");
            runOne(day);
            runOne(day);
            assertThat(chain(day)).contains("RECONCILE READY");
            assertThat(days.get(day).matched()).isNull();
        } finally {
            jdbc.sql("UPDATE jobs SET status = 'DONE' WHERE id = :id")
                    .param("id", late)
                    .update();
        }
        clock.advance(Duration.ofMinutes(1));
        runOne(day);
        assertThat(days.get(day).matched()).isEqualTo(1);
    }

    @Test
    void theBanksFileHasOurPaymentsAndTodayIsNotOverYet() throws Exception {
        Shop shop = fixtures.newShop();
        String id = api.captured(shop);
        LocalDate today = LocalDate.ofInstant(clock.instant(), EndOfDay.INDIA);
        assertThat(start(today)).isEqualTo(409);
        clock.advance(Duration.ofDays(1));
        endOfDay.yesterday(); // what the timer does
        runOne(today);
        assertThat(days.file(today)).contains(",49900,").contains("Capture " + id);
    }

    @Test
    void onlyStaffMayStartADay() throws Exception {
        Shop shop = fixtures.newShop();
        assertThat(mvc.perform(post("/admin/bank-days/2020-01-05").with(shop.key()))
                        .andReturn()
                        .getResponse()
                        .getStatus())
                .isEqualTo(403);
    }
}
