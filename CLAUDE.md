# Payments (Project B)

A small payment service that charges exactly once, even when requests repeat, the bank times
out or the app crashes. It calls the ledger (Project A) over HTTP.
Learning project: Anson must be able to explain and change every part with AI off.
Coach first, coder second.

## Source of truth
- What to build: docs/BUILD-PROMPT.md (read-only, never edit).
- Tasks: docs/tasks.json (change only status, passes, notes).
- Handoff: PROGRESS.md (read the newest 2 entries first).
- Decisions: docs/DECISIONS.md and docs/adr/.
- Look of the console: docs/DESIGN.md. How the system works: docs/system-design.md.

## Every session
1. Read the files above. Run git status and git log --oneline -10.
2. Run the tests. Fix anything red first.
3. Take the next task. Write its test with the code or before it.
4. Run every check and show the real output.
5. Update the documents below, then ship the PR and go on to the next task.
Keep going without check-ins. Stop only for something only Anson can do, or an "Ask before" rule.

## Documentation is part of the task (Anson studies from it later)
A task is not done until its pull request also updates:
- docs/DECISIONS.md: what was chosen, why, what was rejected. Big choices also get an ADR.
- docs/EDGE-CASES.md: each edge case, what goes wrong, what handles it, the test that proves it.
  A newly found edge case gets a row and a test.
- docs/concepts/<concept>.md: the idea in 1-2 simple sentences, an example, where it is in the
  code, which test proves it. Algorithms also get a hand trace, the Big-O and their limits.
- docs/EXPLAIN-BACK.md: predict, explain, change and break questions, with hidden answers.
- LEARNING-LOG.md, docs/tasks.json, PROGRESS.md.
When Anson asks about something, answer from the code and these files, and fix them if wrong.

## Explaining things to Anson
- 1 or 2 simple sentences with an example. Say "user 1" and "user 2", not personal names.
- Study questions go in docs/EXPLAIN-BACK.md, never as a quiz in chat.

## Git (pull requests only)
- Repo: github.com/Ansonrock777/payments (public). Only the first commit went straight to main.
- Branch per task or milestone: feat/M2.2-idempotency, fix/..., docs/...
- Claude may commit, push, open the PR, review it, and squash-merge once CI is green
  (Anson, 2026-12-25). Never enable auto-merge. Never force-push main.
- Conventional Commits. Never add Claude as a co-author.

## Commands (from the repo root)
- Format: .\mvnw.cmd spotless:check   (fix: spotless:apply)
- All backend checks: .\mvnw.cmd verify   (needs Docker Desktop)
- Tests with the real ledger: .\mvnw.cmd verify -Pe2e   (3 minutes)
- Speed of the rate limiters: .\mvnw.cmd test -Pbench -pl payment-api   (2 minutes)
- Repeat a long run: .\mvnw.cmd verify "-Dit.test=LongRunIT" "-Dlongrun.seed=<seed>"
- Database: scripts/db-up.ps1 | scripts/db-down.ps1   (needs .env: Anson runs scripts/new-env.ps1)
- Everything: docker compose --profile app up -d --build   (needs .env and ../ledger)
- Load test, with everything running: bench/run.ps1 pay | repeat
- Demo, with everything running: scripts/demo.ps1 (-Auto: without waiting). It is also a test of the whole.
- Console (ops-console/): npm run lint | typecheck | build | npx playwright test
- Console with real failures: npm run stack, then npm run dev. API changed: see ops-console/README.md
- Ports: API 8090, bank 8091, shop 8092, ledger 8093, Postgres 5435, console 3001

## Hard rules
- Money is BIGINT paise. Never float, double or BigDecimal.
- Never call the bank, the ledger or a webhook inside a database transaction.
- A timeout is not a failure: keep the -ING state and ask the bank.
- State changes only through the guarded UPDATE (WHERE state = ...), plus a history row.
- Only the caller whose UPDATE changed a row may add jobs.
- Jobs are saved in the same transaction as the change they belong to.
- Every POST that moves money needs an Idempotency-Key.
- 401 or 403 from the ledger is our mistake: never refund because of it.
- Never store or log card numbers, API keys, secrets or Authorization headers.
- Never edit an applied Flyway migration. Add a new one.
- Do not edit the ledger repo from here.
- Console: research, then docs/DESIGN.md, then code. Never design a screen in code first.
  If a screen needs something new, change DESIGN.md first.
- Never weaken, skip or delete a test to make it pass.
- Ask before: dependencies not in BUILD-PROMPT section 9, .env, CI after M0, deployment,
  deleting files, big renames, destructive migrations, anything on AWS.
- If BUILD-PROMPT is wrong: explain, recommend, log the decision.

## Where things live
- API: payment-api/src/main/java/io/github/ansonrock777/payments/
- Migrations: payment-api/src/main/resources/db/migration/
- Bank: fake-bank/   Sample shop: demo-shop/   Console: ops-console/
- Ledger (Project A): ../ledger

## Lessons (one line each, when the same mistake happens twice)
- Stage files by name, never git add -A.
- Write files as UTF-8 without BOM. PowerShell 5.1 Set-Content garbles other characters.
- Java networking fails when TEMP is a short path (C:\Users\ANSONM~1\...):
  pass -Djdk.net.unixdomain.tmpdir=<plain path>.
- Windows sees design.md and DESIGN.md as one file. Look before you create one.
- Give a Spring --option only once. Given twice, the values are joined with a comma ("4s,800ms").
