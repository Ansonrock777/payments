# Retries, backoff, jitter and dead jobs

Wait longer after each failure, add a little chance, and stop at some point if nobody will ever answer.

**Example:** The shop's server is off. We try after 1, 2, 4, 8, 16, 32 and 64 seconds, then call the job dead.
A person sees it and presses "retry" when the shop is back.

## Hand trace (first = 1 s, cap = 60 s)

| Failures so far | Doubled | After the cap | Plus up to a quarter |
|---|---|---|---|
| 1 | 1 | 1 | 1 to 1.25 s |
| 2 | 2 | 2 | 2 to 2.5 s |
| 5 | 16 | 16 | 16 to 20 s |
| 7 | 64 | **60** | 60 to 75 s |
| 1,000 | huge | **60** | 60 to 75 s |

**Big-O:** O(log cap). The loop stops as soon as it reaches the cap, so 1,000 failures cost no more than 7 and
the number cannot overflow.

## Why jitter?

100 jobs fail at 12:00:00 because the ledger is off. Without jitter all 100 come back at 12:00:01, again at
12:00:03, and knock it over each time. With a random extra they arrive spread out.

## Who gives up when?

| Job | Tries | Why |
|---|---|---|
| `WEBHOOK` | 8 | A shop may be gone for good |
| `CHECK_BANK`, `LEDGER_*` | No limit | "Off" always ends, and giving up would lose money |
| `SAGA_REFUND`, `EXPIRE_HOLD` | 20 | Over 2 hours. After that the bank has a real problem with it |

**Dead** means "trying again by itself will not help, a person must look". It is not deleted. The staff's
retry is written to the audit log.

## Where

- Code: `Backoff`, `JobType`, `JobWorker.writeDown`, `JobAdmin.retry`
- Proved by: `BackoffTest`, `WebhookTest.T7_...`, `LedgerJobsTest.T6_...`
- Decision: [ADR-0003](../adr/0003-retry-policy-per-job-type.md)
