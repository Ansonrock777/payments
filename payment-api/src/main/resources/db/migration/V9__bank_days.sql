-- V9 (M6.4): the end of each day at the bank. The steps are jobs; this row carries what one step
-- leaves for the next: the bank's file, the ledger's number for it, and the result.

CREATE TABLE bank_days (
    day          DATE        PRIMARY KEY,          -- a day in India (Asia/Kolkata)
    file         TEXT        CHECK (length(file) <= 1048576),
    statement_id BIGINT,
    matched      INT,
    suggested    INT,
    breaks       INT,
    created_at   TIMESTAMPTZ NOT NULL DEFAULT clock_timestamp()
);
GRANT UPDATE (file, statement_id, matched, suggested, breaks) ON bank_days TO payments_app;
