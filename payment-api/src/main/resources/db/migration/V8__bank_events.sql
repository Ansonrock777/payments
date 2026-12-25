-- V8 (M4.1): messages from the bank that we have already dealt with. The bank may send one twice.

CREATE TABLE bank_events (
    event_id    TEXT        PRIMARY KEY CHECK (length(event_id) BETWEEN 1 AND 100),
    bank_key    TEXT        NOT NULL CHECK (length(bank_key) BETWEEN 1 AND 200),
    received_at TIMESTAMPTZ NOT NULL DEFAULT clock_timestamp()
);
