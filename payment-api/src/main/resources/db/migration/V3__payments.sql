-- V3 (M1.2): payments, and an append-only history of every state they have been in.

CREATE FUNCTION payments_forbid_change() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
    RAISE EXCEPTION '% on % is not allowed: this table is append-only', TG_OP, TG_TABLE_NAME;
END;
$$;

CREATE TABLE payments (
    id                BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    -- What shops see. Random, so nobody can guess another payment or count them.
    public_id         TEXT        NOT NULL UNIQUE,
    merchant_id       BIGINT      NOT NULL REFERENCES merchants (id),
    amount_paise      BIGINT      NOT NULL CHECK (amount_paise > 0),
    customer_token    TEXT        NOT NULL CHECK (customer_token ~ '^tok_[a-z_]+$'),
    reference         TEXT        NOT NULL CHECK (length(reference) BETWEEN 1 AND 140),
    state             TEXT        NOT NULL DEFAULT 'CREATED' CHECK (state IN (
                          'CREATED', 'AUTHORISING', 'AUTHORISED', 'CAPTURING', 'CAPTURED',
                          'REFUNDING', 'REFUNDED', 'VOIDING', 'VOIDED', 'FAILED')),
    bank_payment_id   TEXT,
    capture_reference TEXT,
    refund_reference  TEXT,
    -- A refused refund or cancel needs a new bank key next time, so the tries are counted.
    refund_attempt    INT         NOT NULL DEFAULT 0,
    void_attempt      INT         NOT NULL DEFAULT 0,
    failure_reason    TEXT,
    created_at        TIMESTAMPTZ NOT NULL DEFAULT clock_timestamp(),
    updated_at        TIMESTAMPTZ NOT NULL DEFAULT clock_timestamp()
);

-- Money, owner and token can never change after the insert: the app has no right to update them.
GRANT UPDATE (state, bank_payment_id, capture_reference, refund_reference, refund_attempt,
              void_attempt, failure_reason, updated_at) ON payments TO payments_app;

-- Finds payments stuck in an -ING state (recovery).
CREATE INDEX payments_waiting_idx ON payments (updated_at)
    WHERE state IN ('AUTHORISING', 'CAPTURING', 'REFUNDING', 'VOIDING');

CREATE TABLE payment_history (
    id         BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    payment_id BIGINT      NOT NULL REFERENCES payments (id),
    from_state TEXT,       -- NULL for the first row
    to_state   TEXT        NOT NULL,
    cause      TEXT        NOT NULL CHECK (cause IN ('API', 'CALLBACK', 'RECOVERY', 'SAGA', 'EXPIRY')),
    at         TIMESTAMPTZ NOT NULL DEFAULT clock_timestamp()
);
CREATE INDEX payment_history_payment_idx ON payment_history (payment_id, id);

CREATE TRIGGER payment_history_append_only BEFORE UPDATE OR DELETE ON payment_history
    FOR EACH ROW EXECUTE FUNCTION payments_forbid_change();
CREATE TRIGGER payment_history_no_truncate BEFORE TRUNCATE ON payment_history
    FOR EACH STATEMENT EXECUTE FUNCTION payments_forbid_change();
