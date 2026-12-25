package io.github.ansonrock777.payments.e2e;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.httpBasic;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import io.github.ansonrock777.payments.job.JobWorker;
import io.github.ansonrock777.payments.support.E2eTest;
import io.github.ansonrock777.payments.support.JobDriver;
import io.github.ansonrock777.payments.support.PaymentFixtures;
import io.github.ansonrock777.payments.support.PaymentFixtures.Shop;
import io.github.ansonrock777.payments.support.RealLedger;
import io.github.ansonrock777.payments.support.ShopClient;
import io.github.ansonrock777.payments.support.TestClock;
import java.time.Duration;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.web.servlet.MockMvc;

/** Its own bank, ledger and database: a saga of another test would be a real mismatch here. */
@E2eTest
@DirtiesContext(classMode = DirtiesContext.ClassMode.BEFORE_CLASS)
class RealLedgerDayTest {

    @Autowired
    MockMvc mvc;

    @Autowired
    ShopClient api;

    @Autowired
    PaymentFixtures fixtures;

    @Autowired
    JobDriver driver;

    @Autowired
    JobWorker worker;

    @Autowired
    JdbcClient jdbc;

    @Autowired
    RealLedger.App ledger;

    @Autowired
    TestClock clock;

    @Test
    void T10_theBanksFileAndTheLedgerAgree() throws Exception {
        Shop shop = fixtures.newShop(null, ledger.newAccount());
        LocalDate day = LocalDate.ofInstant(clock.instant(), ZoneId.of("Asia/Kolkata"));
        List<String> ids = new ArrayList<>();
        for (int i = 0; i < 5; i++) {
            ids.add(api.captured(shop));
        }
        api.act(shop, ids.get(0), "refund", "r0");
        api.act(shop, ids.get(1), "refund", "r1");
        ids.add(api.authorised(shop)); // no money moved, so it must not be in the file

        clock.advance(Duration.ofDays(1));
        assertThat(mvc.perform(post("/admin/bank-days/" + day)
                                .with(httpBasic(PaymentFixtures.STAFF, PaymentFixtures.STAFF_PASSWORD)))
                        .andReturn()
                        .getResponse()
                        .getStatus())
                .isEqualTo(200);
        ids.forEach(driver::runDue);
        for (long job : jdbc.sql("SELECT id FROM jobs WHERE dedupe_key LIKE 'day:%' ORDER BY id")
                .query(Long.class)
                .list()) {
            assertThat(worker.run(job)).isTrue();
        }

        assertThat(jdbc.sql("SELECT matched, suggested, breaks FROM bank_days")
                        .query()
                        .singleRow())
                .containsEntry("matched", 7)
                .containsEntry("suggested", 0)
                .containsEntry("breaks", 0);
    }
}
