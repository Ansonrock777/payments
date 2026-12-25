-- V4 (M1.4): who on the staff did what. Written in the same transaction as the action, so the two
-- can never disagree. Append-only.

CREATE TABLE audit_log (
    id        BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    actor     TEXT        NOT NULL CHECK (length(actor) BETWEEN 1 AND 100),
    action    TEXT        NOT NULL CHECK (length(action) BETWEEN 1 AND 64),
    entity    TEXT        NOT NULL CHECK (length(entity) BETWEEN 1 AND 64),
    entity_id BIGINT      NOT NULL,
    at        TIMESTAMPTZ NOT NULL DEFAULT clock_timestamp()
);
CREATE INDEX audit_log_entity_idx ON audit_log (entity, entity_id);

CREATE TRIGGER audit_log_append_only BEFORE UPDATE OR DELETE ON audit_log
    FOR EACH ROW EXECUTE FUNCTION payments_forbid_change();
CREATE TRIGGER audit_log_no_truncate BEFORE TRUNCATE ON audit_log
    FOR EACH STATEMENT EXECUTE FUNCTION payments_forbid_change();
