package io.github.ansonrock777.payments.payment.algorithm;

import static io.github.ansonrock777.payments.payment.algorithm.PaymentState.*;
import static org.assertj.core.api.Assertions.assertThat;

import java.util.Set;
import java.util.TreeSet;
import org.junit.jupiter.api.Test;

class PaymentStateTest {

    /** Written out by hand, not read from the table under test. */
    private static final Set<String> LEGAL = Set.of(
            "CREATED>AUTHORISING",
            "AUTHORISING>AUTHORISED",
            "AUTHORISING>FAILED",
            "AUTHORISED>CAPTURING",
            "AUTHORISED>VOIDING",
            "CAPTURING>CAPTURED",
            "CAPTURING>FAILED",
            "CAPTURED>REFUNDING",
            "REFUNDING>REFUNDED",
            "REFUNDING>CAPTURED",
            "VOIDING>VOIDED",
            "VOIDING>AUTHORISED");

    @Test
    void ofAll100PairsOnlyTheLegalMovesAreAllowed() {
        Set<String> allowed = new TreeSet<>();
        for (PaymentState from : values()) {
            for (PaymentState to : values()) {
                if (from.canMoveTo(to)) {
                    allowed.add(from + ">" + to);
                }
            }
        }
        assertThat(allowed).isEqualTo(new TreeSet<>(LEGAL));
    }

    @Test
    void theStatesThatWaitForTheBankAreTheOnesEndingInIng() {
        for (PaymentState state : values()) {
            assertThat(state.isWaitingForBank())
                    .as(state.name())
                    .isEqualTo(state.name().endsWith("ING"));
        }
    }
}
