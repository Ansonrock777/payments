# Payments

A small payment service that charges a customer exactly once, even when requests repeat, the bank
times out or the app crashes in the middle.

Example: a shop asks us to take ₹499. The bank takes it, but its answer gets lost. We do not call that a
failure and we do not try blindly again. We ask the bank what happened, and then finish the payment.

Java 25, Spring Boot 4.2, Postgres 18, and a Next.js 16 page for staff. It writes every payment into my
[double-entry ledger](https://github.com/Ansonrock777/ledger).
**A learning project. No real money, cards or banks.**

<picture>
  <source media="(prefers-color-scheme: dark)" srcset="docs/images/timeline-dark.png">
  <img alt="Staff console: the timeline of one payment. The bank did not answer, we asked again, and had the answer after 5 seconds." src="docs/images/timeline-light.png">
</picture>

The dashed line is the time in which nobody knew if the customer had paid.

## Run it

You need Docker Desktop and Git.

```powershell
git clone https://github.com/Ansonrock777/ledger.git
git clone https://github.com/Ansonrock777/payments.git
cd payments
powershell -ExecutionPolicy Bypass -File scripts/new-env.ps1   # makes .env with random passwords
docker compose --profile app up -d --build                     # about 5 minutes the first time
powershell -ExecutionPolicy Bypass -File scripts/demo.ps1      # the demo: breaks things and shows the result
```

- API: `http://localhost:8090`, described at [/swagger-ui/index.html](http://localhost:8090/swagger-ui/index.html)
- Staff console (needs Node 22): `cd ops-console; npm ci; npm run dev`, then `http://localhost:3001`.
  Sign in as `staff` with `PAYMENTS_STAFF_PASSWORD` from `.env`.
- Tests (needs JDK 25 and Docker): `.\mvnw.cmd verify`, about 5 minutes

## How it fits together

```mermaid
flowchart LR
    shop[Shop] -- "API key + Idempotency-Key" --> api[Payment service]
    api -- "signed webhook" --> shop
    api -- "authorise, capture, refund, void" --> bank[Fake bank]
    bank -- "signed callback" --> api
    api --- db[("Postgres: payments, keys, jobs, history")]
    api -- "deposit, withdrawal, bank file" --> ledger[Ledger]
    ledger --- ldb[(Postgres)]
    console[Staff console] -- "staff login" --> api
```

The bank is a separate app on purpose. The unreliable line between the two is what this project is about.

### The states of a payment

```mermaid
stateDiagram-v2
    [*] --> CREATED
    CREATED --> AUTHORISING
    AUTHORISING --> AUTHORISED: approved
    AUTHORISING --> FAILED: refused
    AUTHORISED --> CAPTURING
    CAPTURING --> CAPTURED: approved
    CAPTURING --> FAILED: refused
    AUTHORISED --> VOIDING: cancelled, or 7 days old
    VOIDING --> VOIDED: approved
    VOIDING --> AUTHORISED: refused
    CAPTURED --> REFUNDING
    REFUNDING --> REFUNDED: approved
    REFUNDING --> CAPTURED: refused
```

A state that ends in **-ING** means "I asked the bank and do not know the answer yet". Only the bank's answer ends it.

### A normal capture

```mermaid
sequenceDiagram
    participant S as Shop
    participant P as Payment service
    participant D as Postgres
    participant B as Bank
    participant L as Ledger
    S->>P: POST /payments/{id}/capture, Idempotency-Key
    P->>D: Transaction 1: save the key, AUTHORISED to CAPTURING, job "check the bank"
    Note over P,B: No transaction is open while we wait
    P->>B: capture, Bank-Key pay_1:capture
    B-->>P: approved
    P->>D: Transaction 2: CAPTURED, answer saved under the key, jobs for ledger and shop
    P-->>S: 200 CAPTURED
    P->>L: job: deposit, with its own fixed key
    P->>S: job: signed webhook
```

### The same capture, and the app dies in the middle

```mermaid
sequenceDiagram
    participant S as Shop
    participant P as Payment service
    participant D as Postgres
    participant B as Bank
    S->>P: POST /payments/{id}/capture, Idempotency-Key
    P->>D: Transaction 1: save the key, AUTHORISED to CAPTURING, job "check the bank"
    P->>B: capture, Bank-Key pay_1:capture
    B->>B: takes the money
    destroy P
    P-xS: the app dies, no answer
    create participant R as Payment service, started again
    D->>R: a job is due: "check the bank"
    R->>B: what happened to pay_1:capture?
    B-->>R: approved
    R->>D: Transaction 2: CAPTURED, answer saved under the key, jobs for ledger and shop
    S->>R: the same request, the same Idempotency-Key
    R-->>S: 200 CAPTURED, Idempotent-Replayed: true
```

If the app dies before the bank was asked, the bank says "never seen", and we send the request with the same key.

## The 10 tests that define "done"

All run against real Postgres. The bank is a real second app that breaks on command.

| Test | What it proves |
|---|---|
| T1 | The same capture 10 times, in a row and at once: one charge |
| T2 | Two captures with different keys at once: one wins, one gets 409 |
| T3 | The bank charges and never answers: ends CAPTURED, one charge |
| T4 | The real jar is killed at 9 different moments: after a restart every payment is right |
| T5 | Repeated and out-of-order bank messages: the state never goes backwards |
| T6 | The ledger is off for 5 minutes: customers still pay, then it catches up, no duplicates |
| T7 | The shop's server is off: growing gaps, then "dead", then staff retry it |
| T8 | One shop floods the API: it gets 429, the others notice nothing |
| T9 | Jobs run in the right order, and jobs that wait for each other in a circle are refused |
| T10 | The bank's file of the day against the ledger: 0 differences |

T1, T6 and T10 also run against the real ledger (`.\mvnw.cmd verify -Pe2e`). A long run sends payments while bank and
app fail at random, and prints a seed to repeat it. In total 204 tests, 5 more with the real ledger, and 21 for the console.

## Numbers

Everything on one laptop (HP Victus 15, Ryzen 5 5600H, 16 GB), k6 with 50 users for 60 seconds. Right after a start it is about half as fast, until Java
has warmed up (90 payments a second):

| What | A second | p95 | Wrong answers |
|---|---|---|---|
| Whole payments (create, then capture) | 155 to 182 | 250 to 320 ms each | 0 of 55,286 |
| The same capture again, with the same key | 7,400 to 9,900 | 11 to 16 ms | 0 of 1,607,037 |

The ledger writes 82 to 88 entries a second, so in that minute about 7,000 to 8,000 waited. They were written 1.5 minutes
later. Nobody had to wait for that, and nothing was lost. All runs, also the slow ones: [bench/README.md](bench/README.md).

## Written by hand

Each has a note in simple words, with an example, the code and the test: heap and scheduler, topological sort, LRU cache,
token bucket and sliding window, backoff with jitter, leases, outbox, saga, state machine, signed messages.
Start at [docs/concepts](docs/concepts/README.md).

## What I did not build

- **Not in the plan:** real banks or cards, a shop website, partial refunds, several banks, other currencies, Kafka, Redis,
  Kubernetes.
- **Not on a server.** It runs in containers on one laptop. AWS is planned, not done.
- **Not proved with several copies of the app.** Jobs are safe for that (leases in the database). The rate limit and the
  answer cache live in the memory of one copy. With two copies a shop could send twice as much.
- **Staff cannot decide everything in the console.** It shows payments and retries dead jobs. New shops, new keys and the
  end of day are API calls.
- **The console's tests do not run in CI yet**, only on my laptop. No real screen reader was tried, only axe and the keyboard.
- **The ledger login is a staff user**, because the ledger has no logins for services yet.

## More

- [Demo script](docs/demo-script.md) · [Design and trade-offs](docs/system-design.md)
- [Edge cases, and the test for each one](docs/EDGE-CASES.md)
- [Decisions and why](docs/DECISIONS.md) · [the 5 big ones](docs/adr)
- [Questions to test yourself](docs/EXPLAIN-BACK.md) · [What was asked for](docs/BUILD-PROMPT.md) · [Research](docs/RESEARCH.md)
