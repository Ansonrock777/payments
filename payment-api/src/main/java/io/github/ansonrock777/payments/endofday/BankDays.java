package io.github.ansonrock777.payments.endofday;

import java.time.LocalDate;
import java.util.List;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
class BankDays {

    /** The numbers are null until the ledger has compared the day. */
    record BankDay(LocalDate day, Long statementId, Integer matched, Integer suggested, Integer breaks) {}

    private final JdbcClient jdbc;

    BankDays(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    void add(LocalDate day) {
        jdbc.sql("INSERT INTO bank_days (day) VALUES (:day) ON CONFLICT DO NOTHING")
                .param("day", day)
                .update();
    }

    void saveFile(LocalDate day, String file) {
        // The first file stays. Once it is uploaded, another one would not fit to its number.
        jdbc.sql("UPDATE bank_days SET file = :file WHERE day = :day AND file IS NULL")
                .param("file", file)
                .param("day", day)
                .update();
    }

    String file(LocalDate day) {
        return jdbc.sql("SELECT file FROM bank_days WHERE day = :day")
                .param("day", day)
                .query(String.class)
                .single();
    }

    void saveStatementId(LocalDate day, long id) {
        jdbc.sql("UPDATE bank_days SET statement_id = :id WHERE day = :day")
                .param("id", id)
                .param("day", day)
                .update();
    }

    void saveResult(LocalDate day, int matched, int suggested, int breaks) {
        jdbc.sql("UPDATE bank_days SET matched = :m, suggested = :s, breaks = :b WHERE day = :day")
                .param("m", matched)
                .param("s", suggested)
                .param("b", breaks)
                .param("day", day)
                .update();
    }

    BankDay get(LocalDate day) {
        return jdbc.sql("SELECT day, statement_id, matched, suggested, breaks FROM bank_days WHERE day = :day")
                .param("day", day)
                .query(BankDay.class)
                .single();
    }

    List<BankDay> newest() {
        return jdbc.sql("""
                        SELECT day, statement_id, matched, suggested, breaks FROM bank_days ORDER BY day DESC LIMIT 60
                        """).query(BankDay.class).list();
    }
}
