package io.github.ansonrock777.payments.payment;

import static io.github.ansonrock777.payments.payment.algorithm.PaymentState.*;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.github.ansonrock777.payments.payment.algorithm.PaymentState;
import io.github.ansonrock777.payments.support.IntegrationTest;
import io.github.ansonrock777.payments.support.PaymentFixtures;
import io.github.ansonrock777.payments.support.PostgresTestDatabase;
import io.github.ansonrock777.payments.support.Race;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.PermissionDeniedDataAccessException;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.IllegalTransactionStateException;
import org.testcontainers.postgresql.PostgreSQLContainer;

@IntegrationTest
class GuardedUpdateTest {

    @Autowired
    PaymentFixtures fixtures;

    @Autowired
    PaymentRepository payments;

    @Autowired
    JdbcClient jdbc;

    @Test
    void everyMoveLeavesOneHistoryRow() {
        Payment p = fixtures.newPayment(fixtures.newShop(), AUTHORISING, AUTHORISED);
        assertThat(p.state()).isEqualTo(AUTHORISED);
        assertThat(fixtures.history(p.id()))
                .containsExactly("null>CREATED", "CREATED>AUTHORISING", "AUTHORISING>AUTHORISED");
    }

    @Test
    void whenTenThreadsMakeTheSameMoveOneWins() {
        Payment p = fixtures.newPayment(fixtures.newShop(), AUTHORISING, AUTHORISED);
        List<Race.Outcome<Boolean>> outcomes = Race.run(10, i -> fixtures.move(p.id(), AUTHORISED, CAPTURING));
        assertThat(outcomes).allMatch(Race.Outcome::ok);
        assertThat(outcomes).filteredOn(Race.Outcome::value).hasSize(1);
        assertThat(fixtures.history(p.id()))
                .filteredOn(h -> h.equals("AUTHORISED>CAPTURING"))
                .hasSize(1);
    }

    /** E43 at the level of the database: a capture and a cancel both start from AUTHORISED. */
    @Test
    void aCaptureAndACancelAtTheSameMomentCannotBothWin() {
        Payment p = fixtures.newPayment(fixtures.newShop(), AUTHORISING, AUTHORISED);
        PaymentState[] targets = {CAPTURING, VOIDING};
        List<Race.Outcome<Boolean>> outcomes = Race.run(2, i -> fixtures.move(p.id(), AUTHORISED, targets[i]));
        assertThat(outcomes).allMatch(Race.Outcome::ok);
        assertThat(outcomes).filteredOn(Race.Outcome::value).hasSize(1);
    }

    @Test
    void anIllegalMoveIsRefusedBeforeItReachesTheDatabase() {
        Payment p = fixtures.newPayment(fixtures.newShop());
        assertThatThrownBy(() -> fixtures.move(p.id(), CREATED, CAPTURED)).isInstanceOf(IllegalStateException.class);
        assertThat(fixtures.history(p.id())).containsExactly("null>CREATED");
    }

    @Test
    void movingOutsideATransactionIsRefused() {
        Payment p = fixtures.newPayment(fixtures.newShop());
        assertThatThrownBy(() -> payments.move(p.id(), CREATED, AUTHORISING, Cause.API))
                .isInstanceOf(IllegalTransactionStateException.class);
    }

    @Test
    void theAppCannotChangeAnAmountOrRewriteHistory() {
        Payment p = fixtures.newPayment(fixtures.newShop());
        for (String sql : List.of(
                "UPDATE payments SET amount_paise = 1 WHERE id = :id",
                "DELETE FROM payments WHERE id = :id",
                "UPDATE payment_history SET cause = 'SAGA' WHERE payment_id = :id",
                "DELETE FROM payment_history WHERE payment_id = :id")) {
            assertThatThrownBy(() -> jdbc.sql(sql).param("id", p.id()).update())
                    .as(sql)
                    .isInstanceOf(PermissionDeniedDataAccessException.class);
        }
    }

    @Test
    void evenTheDatabaseOwnerCannotRewriteHistory(@Autowired PostgreSQLContainer postgres) throws Exception {
        Payment p = fixtures.newPayment(fixtures.newShop());
        try (var owner = PostgresTestDatabase.connectAsOwner(postgres);
                var statement = owner.createStatement()) {
            assertThatThrownBy(() -> statement.executeUpdate(
                            "UPDATE payment_history SET cause = 'SAGA' WHERE payment_id = " + p.id()))
                    .hasMessageContaining("append-only");
        }
    }
}
