package io.github.ansonrock777.payments.audit;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * Who on the staff did what. MANDATORY means "there must already be a transaction": the row is saved
 * together with the action it describes, or not at all.
 */
@Repository
public class AuditLog {

    private final JdbcClient jdbc;

    AuditLog(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public void record(String actor, String action, String entity, long entityId) {
        jdbc.sql("INSERT INTO audit_log (actor, action, entity, entity_id) VALUES (:actor, :action, :entity, :id)")
                .param("actor", actor)
                .param("action", action)
                .param("entity", entity)
                .param("id", entityId)
                .update();
    }
}
