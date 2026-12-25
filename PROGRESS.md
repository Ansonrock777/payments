# Progress

Newest first. One entry per session or milestone.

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
