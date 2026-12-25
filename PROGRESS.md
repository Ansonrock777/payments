# Progress

Newest first. One entry per session or milestone.

## 2026-12-25 · Tasks M2.1 to M2.5 Bank and idempotency · done
Done: fake bank with chosen faults, idempotency keys, create/capture/refund/cancel in two transactions,
one `finish` for every way to learn a result, recovery on a simple timer.
Checks: spotless ok; mvnw verify ok (100 tests, 0 failures).
Red first, protections taken out one at a time, then put back:
- No key check, no guard, a new bank key each time: "expected: 1 but was: 10" charges.
- Key check kept, the other two out: T2 says "expected: 1 but was: 2".
- Recovery with a new bank key: T3 says "expected: 1 but was: 2".
- A timeout treated as a refusal: 8 of 12 bank tests fail.
- Recovery that does not finish the key: "expected: 200 but was: 409", for ever.
- Bank called inside a transaction: the slow bank test fails, no connection left.
Decisions: D-022 to D-028, ADR-0001.
Learning: idempotency, crash recovery, voiding = explained.
Half-done: recovery is a plain timer until M3.2.
Next: M3.1.
Open questions for Anson: none.

## 2026-12-25 · Tasks M1.1 to M1.4 Payments and states · done
Done: shops with API keys, staff login, encrypted secrets, state machine, guarded update, history,
`POST /payments`, `GET /payments/{id}`, audit log.
Checks: spotless ok; mvnw verify ok (61 tests, 0 failures).
Proved by breaking it: without `AND state = :from`, GuardedUpdateTest says "Expected size: 1 but was: 10".
Decisions: D-017 to D-020.
Learning: state machines, guarded update, storing secrets, audit log = explained.
Half-done: none.
Next: M2.1.
Open questions for Anson: .env now also needs PAYMENTS_STAFF_PASSWORD and PAYMENTS_SECRETS_KEY.

## 2026-12-25 · Tasks M0.1 to M0.4 Setup · done
Done: both apps start, Postgres with two roles, Flyway, Testcontainers, ArchUnit, CI, secrets scan.
Checks: spotless ok; mvnw verify ok (21 tests, 0 failures); db scripts tried in a throwaway copy with
an in-memory database; hook blocks a tracked migration and lets other files through.
Decisions: D-014, D-015, D-016.
Learning: nothing from the concept list yet.
Half-done: none.
Next: M1.1.
Open questions for Anson: copy .env.example to .env and set two passwords before using scripts/db-up.ps1.

## 2026-12-25 · Task M7.0 Design file · done
Done: docs/DESIGN.md from two research reports and the ledger's own styles.
Checks: contrast of every text and mark pair measured, all pass.
Decisions: D-012, D-013.
Learning: nothing new.
Half-done: none. The screens are built from this file in M7.1 to M7.4.
Next: M0.1.
Open questions for Anson: none.

## 2026-12-25 · Task S0 Memory files · done
Done: research (docs/RESEARCH.md, docs/EDGE-CASES.md), CLAUDE.md, rules, settings, task list.
Checks: none yet, there is no code.
Decisions: D-001 to D-011.
Learning: nothing explained yet.
Half-done: none.
Next: M7.0 (design file, research is already in), then M0.1.
Open questions for Anson: none.
