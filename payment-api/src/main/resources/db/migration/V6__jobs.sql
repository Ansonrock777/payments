-- V6 (M3.1): work to do later. A row is written in the same transaction as the change it belongs to
-- (outbox), so "captured, but the ledger was never told" cannot happen.

CREATE TABLE jobs (
    id           BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    type         TEXT        NOT NULL CHECK (length(type) BETWEEN 1 AND 40),
    payment_id   BIGINT      REFERENCES payments (id),  -- NULL for jobs that are not about one payment
    data         JSONB       NOT NULL DEFAULT '{}',
    -- The same work can be asked for twice (two crashes, two callers) but is only ever queued once.
    dedupe_key   TEXT        NOT NULL UNIQUE,
    run_at       TIMESTAMPTZ NOT NULL,
    status       TEXT        NOT NULL DEFAULT 'READY'
                             CHECK (status IN ('READY', 'RUNNING', 'DONE', 'DEAD', 'CANCELLED')),
    attempts     INT         NOT NULL DEFAULT 0,
    -- The worker holding the token may work on the job until leased_until. Then anyone may take it over.
    lease_token  UUID,
    leased_until TIMESTAMPTZ,
    last_error   TEXT,
    created_at   TIMESTAMPTZ NOT NULL DEFAULT clock_timestamp(),
    finished_at  TIMESTAMPTZ,
    CHECK ((status = 'RUNNING') = (lease_token IS NOT NULL)),
    CHECK ((lease_token IS NULL) = (leased_until IS NULL))
);
GRANT UPDATE (run_at, status, attempts, lease_token, leased_until, last_error, finished_at) ON jobs TO payments_app;

CREATE INDEX jobs_ready_idx ON jobs (run_at, id) WHERE status = 'READY';
CREATE INDEX jobs_running_idx ON jobs (leased_until) WHERE status = 'RUNNING';
CREATE INDEX jobs_dead_idx ON jobs (id) WHERE status = 'DEAD';
CREATE INDEX jobs_payment_idx ON jobs (payment_id, id);

-- job_id may only run when depends_on_id is DONE.
CREATE TABLE job_dependencies (
    job_id        BIGINT NOT NULL REFERENCES jobs (id),
    depends_on_id BIGINT NOT NULL REFERENCES jobs (id),
    PRIMARY KEY (job_id, depends_on_id),
    CHECK (job_id <> depends_on_id)
);
