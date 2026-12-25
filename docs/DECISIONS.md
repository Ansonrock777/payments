# Decisions

One entry per decision a future reader could ask "why is it like this?" about.
Newest at the bottom. Big ones also have an ADR in [adr/](adr/).

## D-001 (2026-12-25, task S0) Java 25 and Spring Boot 4.2.x, the same as the ledger
Decision: Java 25 and Spring Boot 4.2.x. Exact versions are pinned in M0.1.
Why: both are already installed and proven in Project A, so its helpers can be reused.
Rejected: Java 21 from the older guide. It would be a second version to keep for no gain.
ADR: none.  Decided by: Claude (build prompt default).

## D-002 (2026-12-25, task S0) Claude ships its own pull requests
Decision: Claude commits, pushes, opens a PR, reviews it and squash-merges when CI is green.
Why: same way of working as Project A, and the PR list doubles as study material.
Rejected: asking before every commit (build prompt default), too slow for this pace.
ADR: none.  Decided by: Anson.

## D-003 (2026-12-25, task S0) Build straight through
Decision: go from task to task without check-ins. Study notes are written for later.
Why: Anson wants to study the finished project and ask questions then.
Rejected: one task per session with a stop after each (build prompt 2.3).
ADR: none.  Decided by: Anson.

## D-004 (2026-12-25, task S0) The repo is public from the first commit
Decision: github.com/Ansonrock777/payments is public now. Commits use the GitHub no-reply email.
Why: Anson's choice. It means a secret in any commit is public at once, so the scan starts in M0.4.
Rejected: private until M9 (build prompt default).
ADR: none.  Decided by: Anson.

## D-005 (2026-12-25, task S0) Postgres on port 5435, not 5434
Decision: B's Postgres uses host port 5435.
Why: the build prompt says 5434, but the ledger's `scripts/review-stack.ps1` already uses 5434
for its test database, and both projects should be able to run together.
Rejected: changing the ledger. It must not be edited from here.
ADR: none.  Decided by: Claude.

## D-006 (2026-12-25, task S0) Study questions go in a file
Decision: `docs/EXPLAIN-BACK.md`, not chat. The staff console will be built. AWS is decided at M8.
Why: the same as Project A.
Rejected: quizzes in chat.
ADR: none.  Decided by: Anson (console), Claude (defaults for the rest).

## D-007 (2026-12-25, task M7.0) The console is designed in a file before any code
Decision: research, then `docs/DESIGN.md`, then the screens. New task M7.0.
Why: Anson asked for it. A written design can be checked and argued with before it costs code.
Rejected: designing in code during M7.
ADR: none.  Decided by: Anson.

## D-008 (2026-12-25, tasks M2.5 and M3.6) Cancel and expiry are added
Decision: two new states. AUTHORISED can go to VOIDING, then VOIDED, or back to AUTHORISED if the
bank refuses. A job cancels approvals nobody captured after 7 days.
Why: without it a customer's money could be held for ever. Stripe's holds usually last 7 days.
Rejected: leaving it out and listing it under "not built".
ADR: none.  Decided by: Anson, after the research.

## D-009 (2026-12-25, task M1.4) Staff audit log is added
Decision: one append-only table: who, what, which record, when. Never a secret.
Why: "who pressed Retry?" must have an answer. It costs one table.
Rejected: relying on log files, which are rotated away.
ADR: none.  Decided by: Anson, after the research.

## D-010 (2026-12-25, task M3.7) API keys and webhook secrets can be replaced
Decision: staff can replace both. A replaced API key stops at once. A replaced webhook secret
overlaps with the new one for a while.
Why: a leaked key must be stoppable. A webhook secret needs the overlap because the shop cannot
change its side at the same instant.
Rejected: an overlap for API keys too. For a leaked key, "stops now" is the safer default.
ADR: none.  Decided by: Anson (the feature), Claude (the overlap rule).

## D-011 (2026-12-25, task S0) No permission prompts for git
Decision: `.claude/settings.json` does not ask before commit, push or PR merge. It still blocks
`.env` files and committed migrations, and asks before `docker compose down -v`, aws and terraform.
Why: follows from D-002 and D-003.
Rejected: the build prompt's list, which would stop the build at every commit.
ADR: none.  Decided by: Anson.

## D-012 (2026-12-25, task M7.0) Retry has no "are you sure?" step
Decision: one click on Retry queues the job. The full design is in docs/DESIGN.md.
Why: every job is built to be safe to run twice, so a warning would make a safe button look risky.
Rejected: a confirmation, which the research suggested because reruns in other systems can repeat work.
ADR: none.  Decided by: Claude.

## D-013 (2026-12-25, task M7.0) Dead jobs are grey-violet, not red
Decision: red means "the bank said no". Dead jobs have their own colour, mark and word.
Why: a refusal needs nobody. A dead job needs a person. They must not look the same.
Rejected: red for both.
ADR: none.  Decided by: Claude.

## D-014 (2026-12-25, task M0.1) One Maven build for both apps
Decision: a root `pom.xml` with two modules, `fake-bank` and `payment-api`.
Why: one `mvnw verify` in the repo root checks everything, and versions are pinned once.
Rejected: a separate build per app. It is two commands to forget and two sets of versions.
ADR: none.  Decided by: Claude.

## D-015 (2026-12-25, task M0.1) Versions
Decision: Spring Boot 4.2.1, Java 25, Postgres 18, Spotless 3.12.0, palantir-java-format 2.103.0,
ArchUnit 1.5.1. Looked up on Maven Central on 2026-12-25.
Why: newest patch release of what Project A uses (it has Boot 4.2.0).
Rejected: staying on 4.2.0. One copied test had to change: a refused `CREATE TABLE` is now reported as
`PermissionDeniedDataAccessException`. The database refuses it just the same.
ADR: none.  Decided by: Claude.

## D-016 (2026-12-25, task M0.3) What was copied from Project A
Decision: copied and renamed: `PropertyCheck`, `Race`, `IntegrationTest`, `PostgresTestDatabase`,
`TestProfileGuardTest`, `DatabaseSetupTest`, `RequestIdFilter`, the database scripts and role script,
the migration hook, the secrets scan and the strict JSON settings.
Why: they already work and Anson already knows them.
Rejected: a shared library between the two repos. Two small copies are easier than a third project.
ADR: none.  Decided by: Claude (build prompt section 9).

## D-017 (2026-12-25, task M1.1) Staff pass the shop's ledger account ID in
Decision: `POST /admin/merchants` takes `ledgerAccountId`. Staff create that account in the ledger first.
Why: it is what the build prompt describes (6.8), and adding a shop does not depend on the ledger being up.
Rejected: creating the ledger account from here. One more call that can half-fail, for a rare action.
ADR: none.  Decided by: Claude.

## D-018 (2026-12-25, task M1.1) The service does not start without its secrets
Decision: a missing staff password or secrets key stops the start-up.
Why: a default password in a public repo is an open door.
Rejected: a default with a warning in the log. Nobody reads it.
ADR: none.  Decided by: Claude.

## D-019 (2026-12-25, task M1.2) The app role may update only some columns
Decision: `GRANT UPDATE` names the columns that may change. Amount, shop and token are not among them.
Why: a bug in our own code cannot change how much a customer pays.
Rejected: `GRANT UPDATE ON payments`, which allows everything.
ADR: none.  Decided by: Claude.

## D-020 (2026-12-25, task M1.3) One payment is at most ₹10 crore
Decision: `amountPaise` is 1 to 10,000,000,000.
Why: far above any real order here, and low enough that adding up amounts cannot overflow a `long`.
Rejected: no limit. The largest `long` plus one more payment would become a negative total.
ADR: none.  Decided by: Claude.

## D-021 (2026-12-25, task M1.1) A false alarm in the secrets scan is listed by its exact fingerprint
Decision: `.gitleaksignore` names one line of one commit. The test key is now 32 zero bytes.
Why: the scanner flagged a test key that looked random. No real secret was in it.
Rejected: ignoring the whole test folder, which would hide a real leak there later. Rewriting the
branch, which needs a force push.
ADR: none.  Decided by: Claude.

## D-022 (2026-12-25, task M2.2) A replay is always 200, and only the body is saved
Decision: the first answer to `POST /payments` is 201. A repeat is 200 with `Idempotent-Replayed: true`.
Why: the build prompt says "201 created, 200 done or replayed", so there is no status code to store.
Rejected: a saved status column (in the prompt's table list). It would always hold the same value.
ADR: none.  Decided by: Claude.

## D-023 (2026-12-25, task M2.2) Idempotency keys are never deleted
Decision: no clean-up of old keys.
Why: the app role has no DELETE on purpose, and this service will never hold enough rows to matter.
Rejected: deleting after 24 hours, as Stripe does. Worth it only at a size we do not have. The payment's
state would still stop a second capture (E18).
ADR: none.  Decided by: Claude.

## D-024 (2026-12-25, task M2.2) A request refused for the wrong state gives its key back
Decision: the 409 is thrown inside transaction 1, so the key is rolled back with it.
Why: a shop that refunds too early can send the same request again later and it then works.
Rejected: saving the 409 as the final answer. The shop would get it for ever.
ADR: none.  Decided by: Claude.

## D-025 (2026-12-25, task M2.3) Two transactions around the bank call
Decision: write down the plan, call the bank with no transaction open, write down the result.
Why and rejected: see the ADR.
ADR: [0001](adr/0001-two-transactions-around-the-bank-call.md).  Decided by: the build prompt, confirmed by test.

## D-026 (2026-12-25, task M2.1) The tests start the real fake bank as its own process
Decision: `FakeBankServer` runs the bank's jar on a free port. It stops when the tests stop.
Why: timeouts and cut connections happen on a real network connection, not in a mock.
Rejected: a mocked HTTP client. It only returns what we imagined, for example never half an answer.
ADR: none.  Decided by: Claude.

## D-027 (2026-12-25, task M2.4) What a refusal looks like to the shop
Decision: a declined new payment is 201 with state `FAILED`. A refused refund is 200 with state `CAPTURED`
and a `failureReason`.
Why: the request itself worked and the payment exists. The state says what happened to the money.
Rejected: 402 for a decline. A replay would then have to repeat an error, and the shop would need two ways
to read one result.
ADR: none.  Decided by: Claude.

## D-028 (2026-12-25, task M2.5) Cancelling is `POST /payments/{id}/cancel`
Decision: a shop can let go of an approved payment. States `VOIDING` and `VOIDED`, numbered tries like a refund.
Why: Anson asked for it. A hold that nobody needs blocks the customer's money.
Rejected: using refund for both. A refund writes to the ledger, a void must not.
ADR: none.  Decided by: Anson.

## D-029 (2026-12-25, task M3.1) One jobs table as outbox and scheduler
ADR: [0002](adr/0002-one-jobs-table.md).  Decided by: the build prompt.

## D-030 (2026-12-25, task M3.2) Each kind of job has its own patience
ADR: [0003](adr/0003-retry-policy-per-job-type.md).  Decided by: the build prompt; the 20 tries by Claude.

## D-031 (2026-12-25, task M3.5) Refund only when the ledger itself refuses a capture
ADR: [0004](adr/0004-when-to-run-the-saga.md).  Decided by: the build prompt; the format check by Claude (E47).

## D-032 (2026-12-25, task M3.2) Recovery is a job that is saved before the bank is asked
Decision: transaction 1 also saves "ask the bank about this in 10 seconds".
Why: it is there even if we die during the call, it waits longer after each try, and staff can see it.
Rejected: the timer from M2, which looked at every waiting payment each time.
ADR: none.  Decided by: Claude.

## D-033 (2026-12-25, task M3.1) All times for jobs come from one Java clock
Decision: SQL gets `:now` from the app. Tests put a clock there that they can move.
Why: "off for 5 minutes" and "after 7 days" are tested in seconds, without sleeping.
Rejected: `now()` in SQL, which no test can move.
Limit: two copies of the app with clocks that differ by more than a lease could take each other's jobs. The lease
token still keeps the results right.
ADR: none.  Decided by: Claude.

## D-034 (2026-12-25, task M3.4) The message for the shop is written when the event happens
Decision: the finished text is stored in the job. Every retry sends the same bytes and the same event ID.
Why: a retry one hour later must not say "refunded" in the message about the capture.
Rejected: building it from the payment when sending.
ADR: none.  Decided by: Claude.

## D-035 (2026-12-25, task M3.4) The demo shop checks signatures with its own code
Decision: `demo-shop/DemoShop.java` shares nothing with the service, and a test runs it as its own program.
Why: if both sides used our `Signature` class, a mistake in it would never show.
Rejected: a receiver inside the test only.
ADR: none.  Decided by: Claude.

## D-036 (2026-12-25, task M3.7) An old API key stops at once, an old webhook secret after 24 hours
Decision: see the title. Both actions are in the audit log.
Why: a stolen API key can charge customers. A stolen webhook secret can only fake messages to one shop, and
stopping it at once would make that shop miss real ones.
Rejected: an overlap for both, or for neither.
ADR: none.  Decided by: Claude.

## D-037 (2026-12-25, task M3.3) The real ledger is tested in its own Maven profile
Decision: `mvnw verify -Pe2e` builds the ledger from the repo next to this one. Not in CI.
Why: CI has no copy of the ledger, and building it takes minutes. CI uses a small stub with the same answers.
Rejected: cloning the ledger in CI. Possible later. It needs a CI change, which Anson must approve.
ADR: none.  Decided by: Claude.

## D-038 (2026-12-25, task M4.1) A bank message names the operation, never the new state
Decision: the message carries the bank key (`pay_x:capture`). `finish` checks that this try is the one we wait for.
Why: during a refund, "now CAPTURED" would be a legal move and undo the refund (E20).
Rejected: looking only at the state. We tried it: the old capture message ended the refund.
ADR: none.  Decided by: the build prompt.

## D-039 (2026-12-25, task M4.1) The event is stored in the same transaction as its effect
Decision: `bank_events` has the event ID as primary key. The insert and the state change commit together.
Why: stored first and then a crash would mean the bank's repeat is ignored and the news is lost.
Rejected: no table at all. The guarded update already makes a repeat harmless, but the prompt asks for stored IDs,
and they show staff what the bank sent.
ADR: none.  Decided by: the build prompt; the single transaction by Claude.

## D-040 (2026-12-25, task M4.2) Crashes are tested on the real jar in its own process
Decision: `CrashPoints` calls `Runtime.halt` at a named moment. It needs the `fault-test` profile and a setting.
Why: an exception still runs clean-up code. A power cut does not.
Rejected: throwing an exception in the test; killing the process at a random time only (the long run does that too).
ADR: none.  Decided by: Claude, after the ledger's example.

## D-041 (2026-12-25, task M4.3) Chaos depends on the seed, the bank key and the number of the call
Decision: not on one shared random generator.
Why: threads take turns differently in each run. With a shared generator the same seed would break other calls.
Limit: payment IDs are random, so two runs with one seed have equal odds, not equal faults per payment.
ADR: none.  Decided by: Claude.

## D-042 (2026-12-25, task M4.4) Only final answers are cached, after the commit
Decision: 10,000 answers in memory, found by shop and key. The request hash is still compared.
Why: "not finished yet" changes, a final answer never does. So nothing ever has to be removed by hand.
Rejected: caching everything with a time limit; Redis (one more server for something the table already does).
ADR: none.  Decided by: Claude.

## D-043 (2026-12-25, task M5.1) 100 requests at once, then 50 a second, for each shop
Decision: a token bucket for each shop, asked right after the API key is checked and before anything is saved.
Why: one capture is one request, so 50 a second is far more than a small shop needs. A 429 changes nothing, so the
shop can send the same Idempotency-Key again.
Rejected: one limit for everybody (user 1's flood would block user 2); a limit by IP address (shops can share one).
Limit: requests with a wrong API key are not counted. That belongs in front of the app, in a proxy or firewall.
ADR: [0005](adr/0005-token-bucket-or-sliding-window.md).  Decided by: Claude, the numbers are easy to change.

## D-044 (2026-12-25, task M5.2) The benchmark is a test with its own Maven profile
Decision: `mvnw test -Pbench -pl payment-api`. JMH's annotation processor is named in the compiler plugin.
Why: no extra plugin or module. Since JDK 23 an unnamed processor is silently not run, and no benchmark would exist.
Rejected: a separate Maven module like in Project A.
ADR: none.  Decided by: Claude.

## D-045 (2026-12-25, task M6.2) The table is the truth, the heap is only a reminder
Decision: the scheduler never removes or changes something inside the heap. It reads the table again every 10 seconds.
Why: a wrong or old reminder does no harm, because claiming the job fails. So a restart, a cancelled job and a second
copy of the app need no special code.
Rejected: keeping the heap exactly equal to the table. Every missed change would be a job that never runs.
ADR: none.  Decided by: Claude, after the build prompt.

## D-046 (2026-12-25, task M6.2) The scheduler is told about a job after the commit
Decision: `JobRepository` publishes an event, and `@TransactionalEventListener` hands it over after the commit.
Why: before the commit a worker cannot see the row, and after a rollback there is no job at all.
Rejected: calling the scheduler directly; Postgres LISTEN/NOTIFY (useful only with several copies of the app).
ADR: none.  Decided by: Claude.

## D-047 (2026-12-25, task M6.3) A job gets what it waits for when it is saved, never later
Decision: `addAll` takes a group of jobs, sorts it and saves it. The old `addDependency` is gone.
Why: then a circle can only be inside one group, and that is where we look for it.
Rejected: checking the whole table for circles each time.
ADR: none.  Decided by: Claude.

## D-048 (2026-12-25, task M6.4) The end of the day is looked for every hour
Decision: at half past every hour in India we make sure that yesterday's three jobs exist. Staff can start older days.
Why: the app may be off at midnight. The same key is only stored once, so asking 24 times is the same as once.
Rejected: one timer at 00:30.
ADR: none.  Decided by: Claude.

## D-049 (2026-12-25, task M6.4) A lost statement number needs a person
Decision: if the ledger says it already has the file (409), the job is dead with a clear message.
Why: the ledger does not tell us the number again, and guessing could compare the wrong file.
Rejected: changing a byte in the file to upload it again. The ledger refuses known lines, and it would be a trick.
ADR: none.  Decided by: the build prompt.

## D-050 (2026-12-25, task M6.4) Compare only when the day's own work is finished
Decision: `RECONCILE` waits while a bank check or ledger job from that day is open. Dead jobs do not count.
Why: a late entry looks like a missing one. A dead job does not finish by itself, and there a break is the right answer.
Rejected: a fixed pause. No number is right for a ledger that was off for a day.
ADR: none.  Decided by: the build prompt; bank checks and dead jobs by Claude.

## D-051 (2026-12-25, task M7.2) "Older than this payment", not "page 2"
Decision: the list asks for 50 payments older than the last one it has.
Why: new payments arrive all the time, and with page numbers the rows would shift. It is also fast on a big table.
Rejected: page numbers (E51).
ADR: none.  Decided by: Claude.

## D-052 (2026-12-25, task M7.1) Browsers may call only the staff part, and only from the console
Decision: CORS is open for one address and only for `/admin` and `/jobs`.
Why: a shop's API key belongs on the shop's server. If a browser cannot use it, nobody puts it into a web page.
Rejected: allowing every address; a proxy inside Next.js (one more place that would see the password).
ADR: none.  Decided by: Claude.

## D-053 (2026-12-25, task M7.1) The login lives in memory only
Decision: a reload signs you out, and the sign-in page says so.
Why: what is stored in the browser can be read by any script that gets into the page.
Rejected: localStorage; cookies with sessions (more code, and then CSRF has to be handled).
ADR: none.  Decided by: the build prompt.

## D-054 (2026-12-25, task M7.1) The console's types are made from the API
Decision: a test writes `openapi.json`, the types are made from it, and the same test fails when the API changes.
Why: a renamed field is found by the type check, not by staff.
Rejected: writing the types by hand.
ADR: none.  Decided by: the build prompt; the test by Claude.

## D-055 (2026-12-25, task M7.4) The console is tested with real failures
Decision: `npm run stack` starts a throwaway database, the bank and the API, and causes each kind of trouble for real.
Why: made-up rows would show what we imagine. The real ones showed a mistake in the API at once (E50).
Rejected: a mocked API.
ADR: none.  Decided by: the build prompt.

## D-056 (2026-12-25, task M7.3) The answer ends the check job
Decision: when the bank's answer is saved, the job that would have asked again is cancelled in the same transaction.
Why: otherwise the job of the approval woke up during the capture and asked about that one, beside the capture's own job.
Nobody was charged twice, because both use the same bank key. But the bank got every question twice.
Rejected: letting the job look at its own operation. It would still run for nothing on every payment.
ADR: none.  Decided by: Claude.

## D-057 (2026-12-25, task M8.1) One Dockerfile for both apps
Decision: one build stage makes both jars, and two small targets hold one jar each. The app user has no rights.
Why: both apps share one Maven build. Two files would download everything twice.
Rejected: a Dockerfile in each folder; Spring's image builder (works, but hides what is inside).
ADR: none.  Decided by: Claude.

## D-058 (2026-12-25, task M8.1) A script makes .env, and Anson runs it
Decision: `scripts/new-env.ps1` fills every password with a random value. It never overwrites a file or shows a value.
Why: nine passwords by hand is slow, and people then use easy ones.
Rejected: default passwords in Compose. They would end up on a real server one day.
ADR: none.  Decided by: Claude.

## D-059 (2026-12-25, task M8.1) Only this computer can reach the apps
Decision: Compose opens the ports on 127.0.0.1. The databases of the ledger have no open port at all.
Why: the fake bank does what it is told, by anybody. It must never be reachable from the network.
Rejected: open ports with passwords.
ADR: none.  Decided by: Claude, after the build prompt.

## D-060 (2026-12-25, task M8.2) 8 jobs at the same time instead of 4
Decision: `payments.jobs.workers` is 8.
Why: measured. The ledger caught up with 87 entries a second instead of 53, and payments were not slower.
Rejected: more than 8. The ledger's own limit is about 96 a second.
ADR: none.  Decided by: Claude, by measuring.

## D-061 (2026-12-25, task M9.1) Diagrams in Mermaid, inside the README
Decision: the four diagrams are text in the README. GitHub draws them.
Why: a change to the code and to its diagram can be one pull request, and everybody sees them without another page.
Rejected: archify. Nicer to look at, but a separate page that nobody would open and that goes out of date.
ADR: none.  Decided by: Claude.

## D-062 (2026-12-25, task M9.2) The demo is a script that checks itself
Decision: `scripts/demo.ps1` does all six steps against the real containers and stops with an error if one goes wrong.
Why: commands typed by hand fail in front of people, and this way the demo is one more test of the whole system.
Rejected: a list of commands to copy; a demo with pretend output.
ADR: none.  Decided by: Claude.

## D-063 (2026-12-25, task M9.2) The demo turns the bank's own messages off
Decision: during the demo the bank gets no address for its messages. Afterwards it gets it back.
Why: with them, the bank tells us the result at once, and the payment is finished before the timeout. That is good, but
nobody sees the recovery.
Rejected: showing only the easy case.
ADR: none.  Decided by: Claude, after the first run of the demo.

## D-064 (2026-12-25, task M9.1) docs/system-design.md instead of docs/design.md
Decision: the design document has another name than the build prompt says.
Why: docs/DESIGN.md (the console) came first. Windows treats both names as one file, so one would replace the other.
Rejected: renaming DESIGN.md. The rules and the console's code point to it.
ADR: none.  Decided by: Claude, after it happened.
