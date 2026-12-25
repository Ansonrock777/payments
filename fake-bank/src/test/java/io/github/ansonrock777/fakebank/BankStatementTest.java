package io.github.ansonrock777.fakebank;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import org.junit.jupiter.api.Test;

class BankStatementTest {

    private static final LocalDate DEC_24 = LocalDate.of(2026, 12, 24);

    private Instant now;

    private final Bank bank = new Bank(new Clock() {
        @Override
        public Instant instant() {
            return now;
        }

        @Override
        public java.time.ZoneId getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(java.time.ZoneId zone) {
            throw new UnsupportedOperationException();
        }
    });

    private String perform(Operation operation, String key, boolean refuse) {
        return bank.perform(operation, key, new Bank.Request("pay_1", 500, null, "bp_1"), refuse)
                .reference();
    }

    /** E39: 18:30 in London in winter is midnight in India. */
    @Test
    void aDayEndsAtMidnightInIndia() {
        now = Instant.parse("2026-12-24T18:29:59Z");
        String before = perform(Operation.CAPTURE, "a", false);
        now = Instant.parse("2026-12-24T18:30:00Z");
        String after = perform(Operation.CAPTURE, "b", false);

        assertThat(bank.statement(DEC_24))
                .isEqualTo("bank_line_id,value_date,amount_paise,reference,description\n" + before + ",2026-12-24,500,"
                        + before + ",Capture pay_1\n");
        assertThat(bank.statement(DEC_24.plusDays(1)))
                .contains(after + ",2026-12-25,")
                .doesNotContain(before);
    }

    @Test
    void onlyMoneyThatMovedIsInTheFileAndARefundIsMinus() {
        now = Instant.parse("2026-12-24T10:00:00Z");
        perform(Operation.AUTHORISE, "a", false);
        perform(Operation.CAPTURE, "b", true);
        perform(Operation.VOID, "c", false);
        String refund = perform(Operation.REFUND, "d", false);
        perform(Operation.REFUND, "d", false); // the same key again
        assertThat(bank.statement(DEC_24).lines().skip(1))
                .containsExactly(refund + ",2026-12-24,-500," + refund + ",Refund pay_1");
    }
}
