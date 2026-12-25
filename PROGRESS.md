# Progress

Newest first. One entry per session or milestone.

## 2026-12-25 · Tasks M9.1 to M9.3 README, demo, final checks · done
Done: README with four diagrams, real numbers and "What I did not build"; docs/system-design.md; a demo that runs by itself;
resume bullets; a reading order for the concept notes.
Checks: mvnw verify ok (204 tests, 0 failures) and the real ledger (5 tests); console lint, types, build and Playwright
21 of 21 on the production build; the demo ran through in 63 seconds; diagrams looked at on GitHub; gitleaks over the whole
history: nothing found; every link and every test named in the documents exists.
Found by running the demo: the bank's own message repaired "the bank does not answer" before the timeout (D-063). And the
load test compared the whole database with a bank that forgets on every restart. Now it counts only its own run.
Found before the merge: the new docs/design.md had replaced docs/DESIGN.md, because Windows sees one name. Restored from
git, and the new file has another name (D-064).
Decisions: D-061 to D-064.
Learning: nothing new. Start at docs/concepts/README.md.
Half-done: nothing.
Next: M8.3 (AWS), only if Anson says yes.
Open questions for Anson: AWS, yes or no? May the console checks run in CI too?

## 2026-12-25 · Tasks M8.1 and M8.2 Containers and load · done
Done: one Dockerfile for both apps, everything with `docker compose --profile app up -d --build`, a script that makes
.env, and a load test that also counts the money on all three sides.
Checks: mvnw verify ok (204 tests, 0 failures). Started from a clean clone, also without the ledger. No .env in the
image, no secret in the log of the API.
Measured: 155 to 182 whole payments a second and about 9,500 repeats a second (later also 7,400), 0 wrong answers in 55,286 payments. Bank,
payments and ledger always agreed. All runs are in bench/README.md.
Found by measuring: with 4 jobs at a time our setting slowed the ledger down (53 entries a second). With 8: 82 to 88.
Found by running it again: the first number (182) was the best one, not the typical one. A run right after a start
reaches only 90. Now all runs are listed.
Found before the commit: k6 wrote the API keys of the test shops into the result file. Now it saves only measurements.
Decisions: D-057 to D-060.
Learning: new note "Backlog".
Half-done: nothing. M8.3 (AWS) waits for Anson's yes and is not needed for M9.
Next: M9.1.
Open questions for Anson: AWS, yes or no? May the console checks run in CI too?

## 2026-12-25 · Tasks M7.1 to M7.4 Staff console · done
Done: sign-in, payments, one payment with its timeline, dead jobs with "Retry". Built from docs/DESIGN.md. Two staff
addresses in the API: the list and the detail.
Checks: mvnw verify ok (204 tests, 0 failures); console lint, typecheck and build ok; Playwright 21 of 21, with axe in
light and dark. Looked at: light, dark, 375 px, loading, empty, error, old data, keyboard alone, 320 px.
Found by looking at the screens: "Ask the bank again" was there twice while a payment waited. The check job of the
approval was still alive and asked about the capture (E50, D-056). Fixed, with a test.
Found by the last design check: going back lost the keyboard position, and links were too small for a finger. Fixed.
Proved by breaking it: 6 changes, each made a test fail, all put back. One new test did not fail at first: the bug it
was written for did not exist. The name of the test now says only what it proves.
Decisions: D-051 to D-056.
Learning: new note "How the console talks to the API".
Half-done: nothing.
Next: M8.1.
Open questions for Anson: may the console checks run in CI too? (CI changes after M0 need a yes.)

## 2026-12-25 · Tasks M6.1 to M6.4 Scheduler and end of day · done
Done: our own heap, a scheduler that sleeps until the next job is due (it replaces the polling loop), jobs that wait
for others with circles refused (T9), and the end of the day: fetch the file from the bank, upload it to the ledger,
let the ledger compare (T10).
Checks: spotless ok; mvnw verify ok (196 tests, 0 failures); mvnw verify -Pe2e ok (5 tests with the real ledger).
Proved by breaking it (8 changes, each made a test fail, all put back). The clearest ones:
- Heap swaps with the wrong child: "expected: 17 but was: 19" on the first try.
- Told before the commit instead of after: the real app does not run the new job.
- Late ledger entries not waited for: the day is compared too early.
Fixed in the tests: a "free" port was sometimes given to another program before the app started. And the real-ledger
run could repeat the red result of an earlier run.
Decisions: D-045 to D-050.
Learning: heap, topological sort = explained. New notes: scheduler, end of day.
Half-done: nothing.
Next: M7.1.
Open questions for Anson: none.

## 2026-12-25 · Tasks M5.1 and M5.2 Rate limiter · done
Done: a token bucket for each shop, 429 with Retry-After, a sliding window to compare, a JMH benchmark, ADR-0005.
Checks: spotless ok; mvnw verify ok (169 tests, 0 failures); mvnw test -Pbench ok.
Proved by breaking it (6 changes, each made a test fail, all put back). The clearest ones:
- Multiply before comparing: after a quiet year "expected: 1000 but was: 0" requests get through.
- No lock: "expected: 1000 but was: 1334".
- One bucket for all shops: the quiet shop is refused too.
Measured: 34 to 37 ns for the bucket, 32 to 43 ns for the window. So speed does not decide, bursts and memory do.
Seen on the way: after about 100,000 requests one connection to the database in Docker broke. The app answered 503
with "try again", not 401. That is what we want.
Decisions: D-043, D-044, ADR-0005.
Learning: token bucket, sliding window = explained.
Half-done: nothing. The real-ledger tests (-Pe2e) were last run in M3 and run again in M6.
Next: M6.1.
Open questions for Anson: none.

## 2026-12-25 · Tasks M4.1 to M4.4 Bank messages, crashes, cache · done
Done: signed messages from the bank, crash points, the real jar killed at 9 moments, a long run with random
faults, a cache for final answers.
Checks: spotless ok; mvnw verify ok (159 tests, 0 failures; 10 of them with the real jar in its own process).
The long run passed with 5 different seeds.
Proved by breaking it (8 changes, each made a test fail, all put back). The clearest ones:
- Bank message matched on the state: "expected: REFUNDING but was: REFUNDED".
- Old messages accepted: "expected: 401 but was: 204".
- No check job saved: 4 of 9 crash tests never get a final answer (409 for ever).
- A timeout treated as a refusal: the long run finds a payment that is FAILED but was charged.
Decisions: D-038 to D-042.
Learning: LRU cache = explained. New notes: bank callbacks, crash testing.
Half-done: nothing.
Next: M5.1.
Open questions for Anson: .env now also needs PAYMENTS_BANK_CALLBACK_SECRET (see .env.example).

## 2026-12-25 · Tasks M3.1 to M3.7 Jobs, ledger and webhooks · done
Done: jobs table with leases and dependencies, waits that grow, dead jobs with staff retry, ledger entries,
signed webhooks, demo shop, saga, expiry after 7 days, new API keys and webhook secrets.
Checks: spotless ok; mvnw verify ok (138 tests, 0 failures); mvnw verify -Pe2e ok (4 tests with the real ledger).
Proved by breaking it (11 changes, each made a test fail, all put back). The clearest ones:
- Claiming without checking that the job is free: "Expected size: 1 but was: 8" workers got one job.
- Ledger jobs with 8 tries: T6 says "expected: READY but was: DEAD".
- 401 treated as a refusal: "expected: READY but was: CANCELLED", and the customer was refunded.
- Redirects followed: our server really called /redirected.
Decisions: D-029 to D-037, ADR-0002 to ADR-0004. New edge case E47 (wrong ledger address).
Learning: outbox, leases, backoff, at-least-once, signed webhooks, saga, expiry, rotation = explained.
Half-done: the worker asks the table every second until the scheduler of M6.2.
Next: M4.1.
Open questions for Anson: .env now also needs PAYMENTS_LEDGER_PASSWORD (see .env.example).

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
