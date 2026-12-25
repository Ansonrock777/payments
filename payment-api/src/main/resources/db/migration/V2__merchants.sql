-- V2 (M1.1): shops that may call the API.

CREATE TABLE merchants (
    id                BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    name              TEXT        NOT NULL CHECK (length(name) BETWEEN 1 AND 100),
    -- SHA-256 of the API key, in hex. The key itself is shown once and never stored.
    api_key_hash      TEXT        NOT NULL UNIQUE CHECK (api_key_hash ~ '^[0-9a-f]{64}$'),
    webhook_url       TEXT        CHECK (length(webhook_url) <= 500),
    -- AES-GCM. We must be able to read it back to sign with it, so a hash will not do.
    signing_secret    BYTEA       NOT NULL,
    ledger_account_id BIGINT      NOT NULL CHECK (ledger_account_id > 0),
    created_at        TIMESTAMPTZ NOT NULL DEFAULT clock_timestamp()
);
