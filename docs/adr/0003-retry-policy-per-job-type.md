# ADR-0003: Each kind of job has its own patience
Status: accepted · Date: 2026-12-25 · Task: M3.2

## Context
Eight tries with doubling waits take about 2 minutes. That is right for a shop that may be gone for good. It is
wrong for the ledger: if it is off for 5 minutes, every entry of that time would be dead.

## Decision
Webhooks: 8 tries. Ledger and bank questions: no limit, with waits of at most 60 seconds. Refunds and releases
that we start ourselves: 20 tries, at most 10 minutes apart, which is over 2 hours.

## Alternatives rejected
- One policy for all. Either shops are called for ever or the ledger loses entries.
- Never giving up on refunds. If the bank refuses for 2 hours, more tries do not help. A person should see it.

## Consequences
- A bug in a ledger job repeats every minute for ever. It is logged as an error each time and staff can see the
  tries and the last error.
