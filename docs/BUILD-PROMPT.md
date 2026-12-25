# Build Prompt: Project B, "The Payment Service"

*Give this whole file to Claude Code in a new, empty project folder. Written 2026-12-24 from `Project B payment service guide.md`, the portfolio roadmap (section 3.4), `Project A build prompt.md` and the finished ledger code. No Project B code exists yet, so treat design details as a plan, not as proven.*

---

## 0. Read this first

You are helping **Anson Barreto** build **Project B: a small payment service, like a mini Stripe, that charges a customer exactly once, no matter what goes wrong.** Start from an empty folder.

Anson is a Computer Engineering graduate with about 1.6 years of experience. He knows React, Next.js, TypeScript and Spring Boot, and has just built Project A (a ledger) on the same stack. **The goal is learning plus a portfolio piece, not speed.** Be a coach who also writes code.

**Your first reply must be short:**

1. Say in 5 lines what you understood.
2. Run the read-only checks in 1.3 and report the results.
3. Ask the open decisions in 1.4. Anson may say "use defaults".
4. Say you will then run Session 0 (section 2.2). Then wait.

Do not write any file until Anson answers.

### Anson's standing rules

- **Never commit or push** unless he has asked. Section 1.4 settles how this works here. Use Conventional Commits. **Never add Claude as a co-author.**
- **Ask before:** adding a dependency not listed in section 9, editing `.env` or secrets, changing CI after M0, changing deployment config, deleting files, big renames, major upgrades, destructive migrations.
- Create `.env.example` only. Anson fills in `.env`. Never print secrets.
- Before calling anything done, run format, tests and build and show the output. If a check cannot run, say why.
- Postgres runs in local Docker. The one exception is the short AWS demo in M8.
- No real money, real cards or real bank. Never accept a card number.

---

## 1. Context

### 1.1 Where this fits

- Project A (the ledger) is done: [github.com/Ansonrock777/ledger](https://github.com/Ansonrock777/ledger), on this machine at `C:\Users\Anson Menino Barreto\Desktop\2_Projects\ledger`.
- Project B calls A over HTTP. Project C (a key-value store) comes next.
- **The interview question this project must win:** "What if the server dies after charging but before replying?"
- No source shows that a project like this gets anyone hired. Do not oversell it in the README.

### 1.2 Time and what to cut

About **132 hours**: 124 from the roadmap plus 8 for the staff console in section 8. The guide's dates (22 Feb to early May 2027) were set before A finished early, so use them only as a rough guide.

If late, drop in this order: staff console, sliding window, result cache, job dependency graph, AWS deploy. **Never drop tests T1 to T6 or the security tests.**

### 1.3 Read-only checks

Windows 11 and PowerShell. Run `java -version`, `docker --version`, `docker info`, `node -v`, `npm -v`, `git --version`. Check that the ledger folder exists. List which design skills from 8.6 are available. Install nothing.

### 1.4 Open decisions (ask once, defaults in bold)

1. **Java 25 and Spring Boot 4.2.x, the same as A**, or Java 21 as the older guide says.
2. Repo: **one repo called `payments`, next to `ledger`, private until M9.**
3. Git: **Claude suggests a commit message and waits**, or the way Project A ended up (Claude commits, opens PRs, reviews and merges them itself). That permission was given for A only, so it has to be given again here.
4. Study questions: **written to `docs/EXPLAIN-BACK.md`, not asked in chat** (Anson's choice in A), or asked in chat.
5. Staff console: **build it (M7)** or skip it.
6. AWS: **decide at M8.** It can cost money and needs Anson's own account.

---

## 2. How the build runs across sessions

Claude Code starts every session with no memory. A few files in the repo carry it instead. This method worked for Project A, so keep it.

### 2.1 The project memory files (create all in Session 0)

- **`CLAUDE.md`**: loaded automatically every session. Section 3 says how to make it.
- **`.claude/rules/*.md`**: rules that load only when you work on matching files (section 3.4).
- **`docs/BUILD-PROMPT.md`**: a copy of this file. Read-only. The source of truth for what to build.
- **`docs/tasks.json`**: every task from section 10. You may change only `status`, `passes` and `notes`. Anything else needs Anson's yes and a decision entry.
- **`PROGRESS.md`**: the handoff log, one entry per session, newest first.
- **`docs/DECISIONS.md`**: one short entry per decision. Big ones also get an ADR in `docs/adr/`.
- **`LEARNING-LOG.md`**: one line per concept: `not started`, `explained`, `explain-back passed`, `revisit` or `skipped`.
- **`docs/EXPLAIN-BACK.md`**: study questions, grouped by task.
- **`docs/concepts/<concept>.md`**: one short note per concept. You draft it, Anson rewrites it in his own words.

### 2.2 Session 0: bootstrap (no application code)

1. `git init` with branch `main`. Add `.gitignore` (`.env`, `CLAUDE.local.md`, build output, `node_modules`) and `.gitattributes` (`* text=auto`; LF for `*.sh` and `*.sql`).
2. Copy this prompt to `docs/BUILD-PROMPT.md`.
3. Make `CLAUDE.md` by following section 3. **Show it to Anson and wait for his yes before writing it.**
4. Write the `.claude/rules/` files (section 3.4).
5. Fill `docs/tasks.json` from section 10, every task `todo`.
6. Start `docs/DECISIONS.md` with one entry per answer from section 1.4.
7. Create `PROGRESS.md`, `LEARNING-LOG.md` (every concept from section 11), `docs/EXPLAIN-BACK.md` and the empty folders.
8. Propose `.claude/settings.json` (section 3.5). Write it only after Anson says yes.
9. Suggest the first commit message (`chore: bootstrap project memory files`) and wait.

### 2.3 Every later session

**Start**

1. Read `CLAUDE.md`, the newest 2 entries of `PROGRESS.md` and `docs/tasks.json`. Run `git status` and `git log --oneline -10`.
2. Run the full test suite. If something is red, fix that first.
3. Take the first `todo` task whose `depends_on` are all done. Mark it `in_progress`.
4. Say in 3 to 5 lines what the task is, what "done" means and which concepts it teaches.
5. If it touches more than 2 files or has a design choice, use plan mode first.

**During**

6. Explain, trace a tiny example, then code (section 4). Write the test with the code or before it.
7. Never weaken, skip or delete a test to make it pass.
8. Stay inside the task. Put other ideas in `notes`.
9. Check current official docs before using a library API. Do not trust memory for versions.

**End**

10. Run every check and show the real output, shortened.
11. Update `tasks.json` (`passes: true` only if every `done_when` was shown true), `DECISIONS.md`, `LEARNING-LOG.md`, `EXPLAIN-BACK.md` and `PROGRESS.md`.
12. Ask: did this session teach something `CLAUDE.md` should hold? If yes, update it (section 3.6).
13. Follow the git choice from section 1.4. Then suggest `/clear`.

A task is about 1 to 3 hours and about 6 files or fewer. If it grows past that, propose a split. Never end a session with a red build. If the same fix fails twice, stop, write down what was tried and start fresh.

### 2.4 Decisions

Record anything a future session could ask "why is it like this?" about: versions, defaults, a choice between two sensible options, a gap you filled, any departure from this prompt.

```
## D-007 (YYYY-MM-DD, task M2.2) Short title
Decision: what we chose.
Why: the reason.
Rejected: the other option and why not.  ADR: none.  Decided by: Claude / Anson.
```

### 2.5 When this prompt is wrong

It was written before any code existed. If something is wrong or impossible: stop, tell Anson what the prompt says and what you found (with the error or doc link), recommend one fix, and log the decision. Never edit `docs/BUILD-PROMPT.md`. For small gaps, pick the sensible option, log it and carry on.

---

## 3. How to make the `CLAUDE.md` file

`CLAUDE.md` is the note every new session reads first. A good one saves explaining the project again. A bad one is so long that its rules get ignored.

### 3.1 What goes in, and what stays out

**The test for every line: "Would a new session make a mistake without this?"** If not, leave it out.

Put in:

- One or two lines on what the project is and why it exists.
- **Exact commands** for format, test, build and run, copied from a terminal where they worked.
- **Hard rules** that the code alone does not show.
- Where the important things live.
- Pointers to the memory files in 2.1.
- Lessons: mistakes that already happened, one line each.

Leave out:

- This prompt pasted in. Point to it.
- Anything obvious from reading the code, such as a list of every class.
- General advice like "write clean code".
- Progress and history. Those belong in `PROGRESS.md` and `DECISIONS.md`.
- Passwords, keys and personal details. The file is committed and public.

### 3.2 Steps

1. Copy the template in 3.3. Fill every `<...>` from Anson's answers in 1.4.
2. For a command that does not exist yet, write `(from M0.1)` beside it. **Never invent a command.** Replace it once it has been run.
3. Keep it **under 200 lines**. About 80 is better.
4. Write rules that can be checked. "Every `POST` that moves money needs an `Idempotency-Key`" is good. "Be careful with money" is not.
5. Do not repeat Anson's global rules at length. His own `~/.claude/CLAUDE.md` loads as well. Keep only the ones that are costly to break.
6. Move rules about one folder into `.claude/rules/` (3.4).
7. Show the full draft to Anson and wait for his yes.
8. **Test it.** After `/clear`, ask: "What are the hard rules here, how do I run the tests, and what is the next task?" If the answer is wrong or needs a search, fix the file.

### 3.3 Template

```markdown
# Payments (Project B)

A small payment service that charges exactly once, even when requests repeat, the bank
times out or the app crashes. Calls the ledger (Project A) over HTTP.
Learning project: Anson must be able to explain and change every part with AI off.
Coach first, coder second.

## Source of truth
- What to build: docs/BUILD-PROMPT.md (read-only, never edit).
- Tasks: docs/tasks.json (change only status, passes, notes).
- Handoff: PROGRESS.md (read the newest 2 entries first).
- Decisions: docs/DECISIONS.md and docs/adr/.

## Every session
1. Read the files above. Run git status and git log --oneline -10.
2. Run the tests. Fix anything red first.
3. One task only. Plan mode if it touches more than 2 files.
4. Explain, trace a tiny example, then code with its test.
5. Run every check and show the real output.
6. Update tasks.json, DECISIONS.md, LEARNING-LOG.md, EXPLAIN-BACK.md, PROGRESS.md.
7. Git: <answer from 1.4. Default: suggest a commit message and wait>. Then suggest /clear.

## Commands
- Format: .\mvnw.cmd spotless:check   (fix: spotless:apply)        (from M0.1)
- All backend checks: .\mvnw.cmd verify   (needs Docker Desktop)    (from M0.1)
- Tests with the real ledger: .\mvnw.cmd verify -Pe2e               (from M3.3)
- Database: scripts/db-up.ps1 | scripts/db-down.ps1                 (from M0.2)
- Everything: docker compose --profile app up                       (from M8.1)
- Console (ops-console/): npm run lint | typecheck | build | npx playwright test  (from M7)
- Ports: API 8090, bank 8091, shop 8092, Postgres 5434, console 3001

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
- Ask before: new dependencies, .env, CI, deployment, deleting files, anything on AWS.
- Never weaken, skip or delete a test to make it pass.
- Conventional Commits. Never add Claude as a co-author.
- If BUILD-PROMPT is wrong: stop, explain, recommend, log the decision.

## Explaining things to Anson
- 1 or 2 simple sentences with an example. Say "user 1" and "user 2".
- Study questions go in docs/EXPLAIN-BACK.md, not in chat.

## Where things live
- API: payment-api/src/main/java/io/github/ansonrock777/payments/
- Migrations: payment-api/src/main/resources/db/migration/
- Bank: fake-bank/   Sample shop: demo-shop/   Console: ops-console/
- Ledger (Project A): ../ledger

## Decisions so far (full list in docs/DECISIONS.md)
- Java <version>, Spring Boot <version>, Postgres <version>.
- Retry policy per job type: webhooks 8 tries, ledger keeps trying.

## Lessons (one line each, when the same mistake happens twice)
- Stage files by name, never git add -A.
- Write files as UTF-8 without BOM. PowerShell 5.1 Set-Content garbles other characters.
```

### 3.4 Path rules in `.claude/rules/`

Each file starts with the paths it applies to, then short rules:

```markdown
---
paths:
  - "payment-api/**"
---
# Backend rules
- SQL through JdbcClient, parameterised only. No JPA.
- Every outgoing HTTP call has a connect and a read timeout.
```

Make four:

- **`backend.md`** (`payment-api/**`): the example above, plus no Spring imports in the hand-written algorithms, clocks passed in and never read inside, and Testcontainers only.
- **`migrations.md`** (`**/db/migration/**`): never edit a committed migration; LF line endings; ask before dropping anything.
- **`bank.md`** (`fake-bank/**`): faults are chosen by the test or by a seed, never plain random; keep the charge count per payment.
- **`console.md`** (`ops-console/**`): the design rules from 8.3 to 8.5, shortened. Write this one at M7.

### 3.5 Settings that enforce the rules

`CLAUDE.md` is advice. Settings are enforced. Propose this small `.claude/settings.json`:

- **Deny** reading or editing `.env`, `.env.local`, `.env.production` and similar. List them by name: a blanket `.env.*` would also block `.env.example`.
- **Ask** for `git commit`, `git push`, `gh pr merge`, `docker compose down -v`, and any `aws` or `terraform` command.
- **Hook** (`PreToolUse` on Edit and Write): block edits to a committed Flyway migration. Copy `scripts/hooks/block-applied-migration.ps1` from the ledger and test it once.
- **No hook that runs the full test suite.** It is too slow.

Check the current settings and hook format in the Claude Code docs before writing it.

### 3.6 Keeping it useful

- Anson corrects the same thing twice: add one line under Lessons.
- A command changes: fix it in the same session.
- At the end of each milestone: read the file top to bottom and delete anything stale or obvious.
- Over 200 lines: move folder rules to `.claude/rules/` and history to `DECISIONS.md`.

---

## 4. Teaching method

Anson has mastered a topic when he can **explain it in 2 minutes with no notes and change the code himself with AI off**.

For each concept in section 11:

1. **Explain** in 1 or 2 simple sentences, with an example. Use "user 1" and "user 2", not personal names. Go deeper only if he asks.
2. **Trace** a tiny example by hand (3 to 6 items) before the real code.
3. **Write** small, readable code with its test.
4. **Add questions** to `docs/EXPLAIN-BACK.md`, four per concept:
   - Predict: "For this input, what comes out?"
   - Explain: "Why is it O(...)? What does this line do?"
   - Change: one small change he makes himself.
   - Break: "Name an input that makes it slow or wrong."
5. Mark the concept `explained`. Only Anson's own answers move it to `explain-back passed`.

**Red first for the hard parts.** Where a task says "red first", write the naive version, let the test fail, keep the output in `PROGRESS.md`, then fix it. That output is good README material.

---

## 5. What to build

### 5.1 The players

- **Shop** (merchant): calls your API. A small test program.
- **Payment service**: Project B.
- **Fake bank**: a second small app that misbehaves on purpose.
- **Ledger**: Project A, unchanged.

### 5.2 Requirements

1. A shop creates a payment and the service asks the bank to authorise it.
2. The shop captures it and can later refund it in full.
3. The shop can read a payment's status.
4. A repeated request never charges twice.
5. Every capture and refund is written to the ledger.
6. The shop gets a signed webhook for every result, retried on failure.
7. The service accepts bank messages, including repeats and wrong order.
8. A shop that sends too many requests is slowed down.
9. Background work survives a restart and runs on time.
10. It can run on AWS.

### 5.3 Not building (say so in the README)

Real banks or cards, a shop website, partial refunds, several banks, currencies other than rupees, Kafka, Redis, Kubernetes.

---

## 6. System design

### 6.1 Shape

```
Shop --HTTP--> Payment service --HTTP--> Fake bank
     <-webhook-      |          <-callback-
                 Postgres (B)
                     |
                     +--HTTP--> Ledger (Project A) --> Postgres (A)

Staff console (Next.js) --HTTP--> Payment service
```

One Spring Boot app and one database for B. The fake bank is a separate app because the unreliable network between them is the whole lesson. The worker that runs background jobs lives inside the payment service.

### 6.2 Repo layout

```
payments/
├── CLAUDE.md  PROGRESS.md  LEARNING-LOG.md  README.md
├── .claude/{settings.json, rules/}
├── payment-api/       Spring Boot: merchant, payment, idempotency, bank,
│                      ledger, webhook, job, ratelimit, security, common
├── fake-bank/         small Spring Boot app, state in memory
├── demo-shop/         one plain Java file: calls the API, checks webhooks
├── ops-console/       Next.js staff console (M7)
├── bench/  scripts/  docs/
├── docker-compose.yml  .env.example
└── .github/workflows/ci.yml
```

Heap, topological sort, LRU cache, rate limiters, backoff and the state table are **plain Java with no Spring imports**. An ArchUnit test enforces this.

Ports, chosen so A can run at the same time (A uses 8080, 5433 and 3000): payment API **8090**, fake bank **8091**, demo shop **8092**, B's Postgres **5434**, staff console **3001**.

### 6.3 Payment states

- CREATED can go to AUTHORISING
- AUTHORISING can go to AUTHORISED or FAILED
- AUTHORISED can go to CAPTURING
- CAPTURING can go to CAPTURED or FAILED
- CAPTURED can go to REFUNDING
- REFUNDING can go to REFUNDED, or back to CAPTURED if the refund is refused

Anything else is refused. An "-ING" state means **"I asked the bank and do not know the answer yet"**. A timeout is never treated as a failure.

Every move is one guarded statement, so only one caller can win:

```sql
UPDATE payments SET state = 'CAPTURING', updated_at = clock_timestamp()
WHERE id = :id AND state = 'AUTHORISED'
```

One row updated means you won. Zero means someone else moved it, so read it again. The same transaction writes a `payment_history` row.

### 6.4 Tables

Money is **BIGINT paise**. Times are `TIMESTAMPTZ` in UTC.

- **merchants**: name, `api_key_hash` (unique), webhook URL, encrypted signing secret, `ledger_account_id`.
- **payments**: public ID (random, not a counter), merchant, `amount_paise` (above 0), pretend token, shop's reference, state, bank payment ID, capture reference, refund reference, `refund_attempt`, failure reason, timestamps.
- **payment_history**: payment, from state, to state, cause (`API`, `CALLBACK`, `RECOVERY`, `SAGA`), time. Append-only.
- **idempotency_keys**: merchant, key, operation, request hash, payment, status (`IN_PROGRESS`, `DONE`), saved status code and body. Unique on (merchant, key).
- **jobs**: type, data (jsonb), `run_at`, attempts, status (`READY`, `RUNNING`, `DONE`, `DEAD`, `CANCELLED`), `leased_until`, `lease_token`, last error, `dedupe_key` (unique).
- **job_dependencies**: job, and the job it waits for.
- **bank_events**: the bank's event ID (primary key), type, received time.

Use two database roles as in A: an owner for Flyway, and an app role with no DELETE or TRUNCATE.

### 6.5 API

Errors are RFC 9457 `ProblemDetail`. Unknown JSON fields are rejected.

**Shop** (header `Authorization: Bearer <api key>`)

- `POST /payments` with `amountPaise`, `customerToken` and `reference`
- `POST /payments/{id}/capture`
- `POST /payments/{id}/refund`
- `GET /payments/{id}`

**Bank**: `POST /bank/callbacks`, signed by the bank.

**Staff** (HTTP Basic, one staff user from the environment)

- `POST /admin/merchants` (shows the API key and signing secret once)
- `GET /admin/payments`, `GET /admin/payments/{id}` (with history and jobs)
- `GET /jobs/dead`, `POST /jobs/{id}/retry`

Every `POST` that moves money needs an `Idempotency-Key`. Status codes: 201 created, 200 done or replayed, **202 the bank has not answered yet**, 400, 401, 404 (also for another shop's payment, so IDs do not leak), 409 (wrong state, key still in progress, or key reused with different data), 429 with `Retry-After`.

### 6.6 The heart: one capture, step by step

1. Check the API key, then the rate limit.
2. **Transaction 1:** insert the idempotency key with `ON CONFLICT DO NOTHING`; move AUTHORISED to CAPTURING; commit.
   - Key exists and is `DONE`: return the saved answer with `Idempotent-Replayed: true`.
   - Key exists and is `IN_PROGRESS`: 409 with `Retry-After`.
   - Key exists with a different request hash: 409.
3. **Call the bank with no transaction open**, using a fixed bank key: `<payment id>:capture`.
4. **Transaction 2:** move CAPTURING to CAPTURED; add the jobs "write to ledger" and "tell the shop"; save the answer under the key; commit.
5. Reply.
6. The worker runs the jobs.

Step 4 is the **outbox pattern**: the to-do note is saved together with the change, so it cannot be forgotten.

Why not one big transaction? A rollback cannot un-charge the bank, and waiting on the network would hold row locks.

**What happens if the app dies**

- Before transaction 1 commits: nothing happened. The shop retries.
- Between 1 and 2: the payment is stuck in CAPTURING. Recovery asks the bank, then finishes it.
- After 2, before the reply: the shop retries and gets the saved answer.
- During a job: the lease runs out and the job runs again. The ledger key and the webhook event ID absorb the repeat.

### 6.7 Traps to handle (each needs a test)

These are easy to miss, and some are not in the original guide.

1. **One way to finish.** The reply, the callback and the recovery job can all learn the result. All three must call the same `finishCapture` method. Only the one whose guarded `UPDATE` changes a row may add jobs. It must also complete the idempotency key, or a recovered payment leaves its key `IN_PROGRESS` forever.
2. **Match bank messages to the operation, not to the target state.** REFUNDING may go back to CAPTURED when a refund is refused. So a late "capture succeeded" message arriving during a refund could look like a legal move back. Act on (operation, bank key, outcome), never on "the bank says CAPTURED".
3. **A second refund try needs a new bank key.** After a refusal, the old key would only replay the refusal. Use `<payment id>:refund:<attempt>`. Retries of the same attempt keep the same key.
4. **"Unknown to the bank" is not "failed".** If a status check says the bank never saw the key, send the same request again with the same key.
5. **A refund's ledger job must wait for the capture's ledger job.** Otherwise the withdrawal can reach the ledger first and be refused for lack of funds. Add a `job_dependencies` row.
6. **Eight tries is not enough for the ledger.** Waits of 1, 2, 4 ... 64 seconds add up to about 2 minutes, but T6 turns the ledger off for 5. Use a policy per job type: webhooks stop after 8 tries. Ledger jobs keep trying, with waits capped at 60 seconds, for as long as the ledger is only unavailable.
7. **An old worker must not overwrite a new one.** Finish a job only `WHERE id = :id AND lease_token = :token`.
8. **Do not hold a transaction open while a job runs.** Claim in a short transaction, work, then finish in another.

### 6.8 Connecting to Project A (checked in its code on 2026-12-24)

Do not edit the ledger repo from here. If it needs a change, propose it as its own PR there.

- **Login:** HTTP Basic. `POST /deposits` and `POST /withdrawals` need the STAFF role, so B signs in as the seeded `staff` user, with the password from `.env`. Note in the README that a real system would use a separate, narrower service account.
- **Shop accounts:** the ledger has no sign-up. Its seeded users are `asha`, `ravi` and `staff`. For each shop, staff calls `POST /accounts` with `ownerUserId` set to a seeded USER, and B stores the new account ID.
- **Capture:** `POST /deposits` with `accountId`, `amountPaise`, `bankReference` and `memo`. Header `Idempotency-Key: <payment id>:ledger:capture`. 201 is new, 200 is a replay. Both are success.
- **Refund:** `POST /withdrawals`, same shape, key `<payment id>:ledger:refund`.
- **`bankReference`** is the bank's own reference: 140 characters at most, no control characters. Give the capture and the refund **different, random** references. The ledger flags near-identical references as likely typos.
- **What each answer means:**
  - Timeout, 5xx or 429: try again. Obey `Retry-After`.
  - 401 or 403: B is misconfigured. Keep the job, log an error, and **do not refund anyone**.
  - 409: the key was used with different data. This is a bug. Mark the job dead for a person to look at.
  - 400, 404 or 422 on a **capture** deposit: refused for good. Start the saga.
  - 422 on a **refund** withdrawal: the money has left the shop's ledger account, but the bank has already refunded. Mark the job dead so staff can retry it.
- **Saga** (undoing an earlier step): the ledger refused the deposit for good, so refund at the bank, record cause `SAGA`, and cancel any ledger job waiting on that deposit.
- **End of day:** the fake bank writes a CSV. Upload it to `POST /statements` (multipart field `file`), then `POST /reconciliations` with `statementId`. The reply has `matched`, `suggested` and `breaks`.
  - Header, exactly: `bank_line_id,value_date,amount_paise,reference,description`. Money in is plus, money out is minus. At most 10,000 rows and 1 MB. Dates are in `Asia/Kolkata`.
  - Drain the ledger jobs before reconciling, or entries that are only late look missing.
  - Saga payments appear at the bank but not in the ledger. They are real mismatches for staff to explain, so keep them out of T10.
  - Uploading the same file again gives 409 without the statement ID. If B dies between the upload and saving the ID, it cannot continue alone. Default: mark the job dead with a clear message.

### 6.9 The fake bank

Endpoints: authorise, capture, refund, status by bank key, and the end-of-day statement. It keeps its own idempotency by bank key, so a repeated key returns the first result.

Misbehaviour is **chosen by the test, not random**, so failures can be repeated: refuse; charge and then time out; time out without charging; return 500; send a callback twice; send callbacks out of order; answer slowly. Pretend tokens such as `tok_ok` and `tok_declined` choose the result. A seeded random mode is for the long run in M4.

It counts charges per payment, so a test can check "charged once" at the bank and not only in B's database. State is in memory: restarting the bank loses it. Say so in the README.

### 6.10 Webhooks

- Body: event ID, type, payment ID, state, amount, time.
- Header: `Payments-Signature: t=<unix seconds>,v1=<hex HMAC-SHA256 of "t.body">`. Sign the exact bytes sent.
- The receiver compares with `MessageDigest.isEqual` and rejects anything older than 5 minutes. Each retry gets a new time and signature but **the same event ID**.
- Delivery is **at least once** and not in order. The demo shop must ignore event IDs it has already seen.
- Only a 2xx reply is success. Use short timeouts. Do not follow redirects.

### 6.11 Security

- API keys are 32 random bytes. Store only a SHA-256 hash. A slow hash like BCrypt is for guessable passwords and would slow down every request.
- Signing secrets must be readable to sign with, so encrypt them (AES-GCM from the JDK) with a key from `.env`.
- Only staff can set a webhook URL. Otherwise a shop could point your server at your own network.
- A shop can only see its own payments.
- Reject any `customerToken` that does not match `tok_[a-z_]+`, so a card number can never be stored.
- Limit body size. Errors show no stack trace or SQL. Logs never contain keys, secrets or the Authorization header.

---

## 7. Algorithms and acceptance tests

### 7.1 Algorithms, written by hand and used for real

Test each one against a simple trusted version, using the seeded `PropertyCheck` helper copied from A.

- **State machine**: a table of allowed moves. O(1).
- **Token bucket**: the live rate limiter, one bucket per shop. It must be thread-safe and take its clock as an input so tests need no `sleep`. O(1).
- **Sliding window**: a second limiter using a queue of request times, to compare. O(1) on average.
- **Binary min-heap**: the scheduler's next due jobs. Compare with `PriorityQueue`. O(log n).
- **Topological sort** (Kahn's algorithm): orders dependent jobs and refuses a circle. O(jobs + links).
- **LRU cache**: a hash map plus your own linked list, for saved answers. Compare with `LinkedHashMap` in access order. O(1).
- **Backoff with jitter**: 1, 2, 4, 8 seconds plus a random extra, with a cap.

Limits to write down honestly:

- The jobs table is the truth. The heap is only a copy, rebuilt after a restart.
- Fill the cache only after the commit, and only with `DONE` answers. Still check the request hash on a hit.
- The limiter is in memory. Two copies of the app would each allow the full limit.

### 7.2 The 10 tests that define "done"

Automated, on real Postgres through Testcontainers, named `T1_...` to `T10_...`.

- **T1.** The same capture 10 times, in a row and all at once: charged once at the bank, one ledger entry.
- **T2.** Two captures with different keys at the same moment: one wins, one gets 409.
- **T3.** The bank charges, then times out: ends CAPTURED, charged once.
- **T4.** Kill the app between each step of 6.6 (the real jar, in its own process): every payment finishes correctly after a restart, and its idempotency key is `DONE`.
- **T5.** Repeated and out-of-order bank messages: the state never goes backwards. Include trap 2.
- **T6.** Ledger off for 5 minutes: payments still work, then the ledger catches up with no duplicates. Use a fake clock in the normal test, and one real run for the demo.
- **T7.** Shop's server off: the webhook is retried with growing gaps, then marked dead. A staff retry delivers it.
- **T8.** One shop floods the API: it gets 429 and other shops are fine.
- **T9.** Jobs with dependencies run in the right order, and a circle is refused.
- **T10.** End-of-day file into the real ledger: `suggested` and `breaks` are both 0. Use a fresh ledger database.

**Security tests, also required:** a wrong, old or missing signature is rejected (webhooks and bank callbacks); shop 1 cannot read or capture shop 2's payment; a shop key cannot reach staff endpoints; the same key with a different amount gets 409; a card-like token is refused; errors leak nothing.

Most tests use a small stub ledger. T1, T6 and T10 also run against the real ledger image in a separate `e2e` Maven profile.

---

## 8. Design: staff console and diagrams

### 8.1 What it is for

The console is what a recruiter sees in the demo video. It answers one question for staff: **"What happened to this payment, and is anything stuck?"** It is a tool, not a landing page. A shop website stays out of scope.

### 8.2 Three screens

1. **Payments**: a table with time, shop, reference, state and amount. Filter by state. Show counts for "waiting for the bank" and "dead jobs" at the top.
2. **Payment detail**: the timeline (8.4), the bank references, and the jobs with attempts, next try and last error.
3. **Dead jobs**: type, payment, last error and a Retry button.

Plus a sign-in screen for the staff user.

### 8.3 Look

Keep it a sibling of the ledger's review page, so the two projects read as one body of work. The ledger's tokens are in `ledger/review-ui/src/app/globals.css`.

- **Reuse:** paper `#F6F7F5`, surface `#FFFFFF`, ink `#1C2321`, IBM Plex Sans for text, IBM Plex Mono for amounts and IDs, and light and dark mode.
- **Change the accent:** the ledger is green, so use an ink blue here. Start from `#1F4E8C` and choose a lighter one for dark mode.
- **Colour only carries meaning:** done, waiting, failed, dead. Always with a word beside it, never colour alone.
- **Layout:** quiet and dense, with tables and thin rules. No card grids, gradients, big number tiles, shadows on everything or decorative icons.
- **Numbers:** right-aligned with `tabular-nums`. Format rupees with `Intl.NumberFormat('en-IN', { style: 'currency', currency: 'INR' })` in one tested helper that never goes through a float.
- **Words:** plain. "Waiting for the bank" beats "CAPTURING". Show the real state name in small mono text beside it.

### 8.4 The one memorable part: the timeline

A vertical line of what happened, built from `payment_history`: state, time, cause and the gap since the last step.

**The time spent not knowing is drawn differently.** Between CAPTURING and CAPTURED the line is dashed, with a label such as "Bank did not answer. Asked again after 5 s." This shows the main idea of the project at a glance: a timeout is not a failure.

### 8.5 Behaviour

- **States:** every screen has loading, empty ("No dead jobs") and error with a retry button.
- **Refresh:** poll every few seconds while a payment is waiting. No websockets.
- **Retry:** disable the button while it runs, then show a toast with the result.
- **Keyboard:** `j` and `k` move, `Enter` opens, `Esc` goes back. Focus is always visible.
- **Accessibility:** WCAG 2.2 AA contrast, real labels and real buttons. An axe check runs in the Playwright test.
- **Small screens:** usable at 375 px wide. Tables may become stacked rows.
- **Motion:** short CSS transitions only. Respect `prefers-reduced-motion`.
- **Security:** keep the staff password in memory only. Show all text as text, never as HTML.

### 8.6 Libraries and design skills

Use the ledger UI's set: Next.js, React, strict TypeScript, Tailwind, `@base-ui/react`, `sonner`, `clsx`, `class-variance-authority`, `next-themes`, TanStack Query, `openapi-typescript`, `openapi-fetch`, Playwright and axe. Ask before adding more.

Order of work in M7, using each skill only if it is available:

1. Anson types `/pick-ui-library` if a new UI need appears. Claude cannot start it.
2. Read `frontend-design` and `emil-design-eng` before writing screens.
3. Write the choices (colours, type, spacing, table density) in `DECISIONS.md` **before** coding.
4. Build with real data from the failure tests, not made-up rows.
5. Take screenshots in light, dark and 375 px. Look at them and fix what is off.
6. Run `design-taste-frontend` and `design:accessibility-review` as final checks.

### 8.7 Diagrams for the README

Four, made with the `archify` skill if present, or Mermaid: the system, the payment states, one normal capture as a sequence, and **the same capture with a crash in the middle**. Every label must match the code.

---

## 9. Tools

Pin exact versions in M0.1 after checking official pages, and log them. Start from the ledger's `pom.xml`, which already works.

- **Backend:** Spring Boot (web MVC, validation, security, JDBC, Flyway, actuator), Postgres 18, `JdbcClient` with visible SQL, springdoc, Spotless. No JPA.
- **HTTP calls:** Spring's `RestClient` with connect and read timeouts always set.
- **Tests:** JUnit, AssertJ, Testcontainers, ArchUnit, and the `PropertyCheck` helper from A (not jqwik; A's ADR-0004 says why).
- **Speed:** JMH for the limiter, k6 through Docker for the service. JDK 23 and later no longer run annotation processors by default, so set JMH's processor explicitly in the Maven compiler plugin or no benchmarks are generated.
- **Worth copying from A:** `PropertyCheck`, `Race`, `IntegrationTest`, `CrashPoints`, `RequestIdFilter`, the migration hook, the CI files and the strict JSON settings. Say where each came from.

**Docker Compose:** B's Postgres, the payment API, the fake bank, and the ledger with its own Postgres. Build the ledger from `${LEDGER_PATH:-../ledger}/ledger-api` and mount its `db/init` folder. Use a separate volume so B's tests never touch A's data.

**Known Windows trap from A:** if `TEMP` is a short path like `C:\Users\ANSONM~1\...`, Java networking can fail with "Unable to establish loopback connection". Pass `-Djdk.net.unixdomain.tmpdir=<plain path>`.

---

## 10. Milestones and tasks

Hours are estimates. Every task also needs all checks green.

### M0. Setup (about 6 hours, not counted in the 132)

- **S0** Memory files, `CLAUDE.md` approved.
- **M0.1** `payment-api` and `fake-bank` start; versions pinned; Spotless.
- **M0.2** Postgres in Docker on 5434 with two roles and `scripts/`.
- **M0.3** Flyway, Testcontainers, `PropertyCheck`, ArchUnit rule.
- **M0.4** CI, secrets scan, settings and hook.

### M1. Payments and states (10 hours)

- **M1.1** Merchants, API keys, encrypted secrets, staff login. Tests: wrong key 401, shop key on a staff endpoint 403.
- **M1.2** Payment and history tables, state machine, guarded update. Tests: every illegal move is refused; two threads, one winner.
- **M1.3** `POST /payments` (stays CREATED for now) and `GET /payments/{id}`. Tests: validation, shop 1 cannot see shop 2's payment.

### M2. Bank and idempotency (18 hours)

- **M2.1** Fake bank with chosen misbehaviour and its own tests.
- **M2.2** Idempotency keys. Red first: capture twice without them and watch two charges.
- **M2.3** Authorise and capture in two transactions. Tests: **T1, T2**.
- **M2.4** Refund, timeouts and a `recoverStuck` method, called by a simple timer for now. Tests: **T3**, refused refund then a second try.

### M3. Jobs, ledger and webhooks (18 hours)

- **M3.1** Jobs table and worker: `FOR UPDATE SKIP LOCKED`, leases, dependencies respected when claiming. Red first: two workers take one job.
- **M3.2** Backoff, jitter, a policy per job type, dead jobs, staff retry. Move recovery into a job.
- **M3.3** Ledger client and jobs. Test: **T6**.
- **M3.4** Signed webhooks and the demo shop. Tests: **T7**, bad signature rejected.
- **M3.5** Saga. Test: the ledger refuses for good, and the customer is refunded once.

### M4. Bank messages, crashes and cache (18 hours)

- **M4.1** Signed callbacks, stored event IDs. Test: **T5**.
- **M4.2** Crash points and kill tests. Test: **T4**.
- **M4.3** Seeded long run with random faults. Check: charges at the bank match captured payments and ledger entries.
- **M4.4** LRU cache for saved answers.

### M5. Rate limiter (16 hours)

- **M5.1** Token bucket, wired in per shop. Test: **T8**.
- **M5.2** Sliding window, JMH comparison, ADR.

### M6. Scheduler (24 hours)

- **M6.1** Heap with property tests.
- **M6.2** Scheduler: load due jobs into the heap, sleep until the next one, wake early for a sooner job, rebuild after a restart. Replaces the simple polling loop.
- **M6.3** Topological sort and circle check. Test: **T9**.
- **M6.4** End-of-day chain: get the bank file, upload, reconcile. Test: **T10**.

### M7. Staff console (8 hours)

- **M7.1** Design choices logged; scaffold and typed client; sign-in.
- **M7.2** Payments list and dead jobs.
- **M7.3** Payment detail with the timeline.
- **M7.4** Playwright test "find a dead job, retry it, see it done" with axe; screenshots reviewed.

### M8. Load and AWS (10 hours)

- **M8.1** Container images and a full Compose start from a clean clone.
- **M8.2** k6: requests per second and p95 with the laptop named. Also measure how long the ledger backlog takes to drain. A managed about 96 deposits per second into one hot account, so it will probably be the slow part.
- **M8.3** AWS, only after Anson says yes: one EC2 server and one RDS database.
  - **Anson sets the billing alert first.** Check current free-tier terms and show him the expected cost.
  - He signs in and enters all credentials himself.
  - Only the payment API is reachable, and only from his IP. RDS, the fake bank and the ledger stay private.
  - RDS does not run Docker init scripts, so create the database roles by hand.
  - Delete everything after the demo and check that nothing is still billing.

### M9. Docs and demo (10 hours)

- **M9.1** README, diagrams, `docs/design.md`, ADRs.
- **M9.2** Demo script (3 minutes): pay twice; bank times out; kill the app mid-capture; ledger off and catching up; the timeline; zero mismatches.
- **M9.3** Resume bullets with measured numbers only, a secrets scan, final checks. Ask before making the repo public.

**ADRs to write:** two transactions around the bank call; one jobs table as outbox and scheduler; retry policy per job type; token bucket or sliding window; when to run the saga.

---

## 11. Concepts to master

State machines · idempotency across a network call · crash recovery · outbox · at-least-once delivery · retries, backoff, jitter and dead jobs · leases and `SKIP LOCKED` · signed webhooks · saga · token bucket · sliding window · heap · topological sort · LRU cache · AWS deploy basics and reading logs

---

## 12. Finished when

1. T1 to T10 and the security tests pass, in CI where possible.
2. A clean clone starts with the README's commands.
3. The README has the four diagrams, real numbers with the laptop named, and a "what I did not build" section.
4. The console passes lint, type check, build, Playwright and axe.
5. At least 3 ADRs exist, and `DECISIONS.md` explains the rest.
6. `CLAUDE.md` is under 200 lines, and every command in it works.
7. No secrets in git.

Read for ideas and write your own code: [Brandur on idempotency keys](https://brandur.org/idempotency-keys), [Stripe webhooks](https://docs.stripe.com/webhooks), [Stripe on rate limiters](https://stripe.com/blog/rate-limiters), [db-scheduler](https://github.com/kagkarlsson/db-scheduler).

---

## Appendix. Templates

**`docs/tasks.json`**

```json
{
  "project": "payments",
  "rules": "Claude may change only status, passes and notes.",
  "tasks": [
    {
      "id": "M2.3",
      "title": "Authorise and capture in two transactions",
      "depends_on": ["M2.2"],
      "concepts": ["two-phase call", "guarded update"],
      "done_when": [
        "T1 passes in a row and all at once",
        "T2 passes",
        "All checks green"
      ],
      "tests": ["T1_sameCaptureTenTimesChargesOnce"],
      "status": "todo",
      "passes": false,
      "notes": ""
    }
  ]
}
```

`status` is `todo`, `in_progress`, `done` or `blocked`.

**`PROGRESS.md` entry**

```markdown
## YYYY-MM-DD · Task M2.3 Authorise and capture · done
Done: two transactions around the bank call, fixed bank key, saved answers.
Checks: spotless ok; mvnw verify ok (N tests, 0 failures).
Decisions: D-012.
Learning: outbox = explained.
Half-done: none.
Next: M2.4.
Open questions for Anson: none.
```

**ADR (`docs/adr/0001-title.md`)**

```markdown
# ADR-0001: Title
Status: accepted · Date: YYYY-MM-DD · Task: M2.3

## Context
The problem and what pulls in different directions.

## Decision
What we chose, in one or two sentences.

## Alternatives rejected
- The other option, and why not.

## Consequences
What gets harder, and what would make us change our mind.
```
