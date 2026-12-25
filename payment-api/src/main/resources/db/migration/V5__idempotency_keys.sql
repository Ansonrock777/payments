-- V5 (M2.2): one row per Idempotency-Key a shop has sent. The unique index is what stops a double charge
-- when the same request arrives twice, even at the same instant.

CREATE TABLE idempotency_keys (
    id            BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    merchant_id   BIGINT      NOT NULL REFERENCES merchants (id),
    key           TEXT        NOT NULL CHECK (length(key) BETWEEN 1 AND 255),
    operation     TEXT        NOT NULL CHECK (operation IN ('AUTHORISE', 'CAPTURE', 'REFUND', 'VOID')),
    request_hash  TEXT        NOT NULL,
    payment_id    BIGINT      REFERENCES payments (id),
    -- Which try of a refund or cancel this key started (0 for the others).
    attempt       INT         NOT NULL DEFAULT 0,
    status        TEXT        NOT NULL DEFAULT 'IN_PROGRESS' CHECK (status IN ('IN_PROGRESS', 'DONE')),
    -- TEXT, not JSONB: a replay must send back exactly the same bytes.
    response_body TEXT,
    created_at    TIMESTAMPTZ NOT NULL DEFAULT clock_timestamp(),
    UNIQUE (merchant_id, key),
    CHECK ((status = 'DONE') = (response_body IS NOT NULL))
);
GRANT UPDATE (payment_id, attempt, status, response_body) ON idempotency_keys TO payments_app;

-- Whoever learns the bank's answer finds the waiting key through this.
CREATE INDEX idempotency_keys_open_idx ON idempotency_keys (payment_id, operation, attempt)
    WHERE status = 'IN_PROGRESS';
