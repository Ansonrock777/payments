# Leases and SKIP LOCKED

A worker does not own a job, it **borrows** it for 60 seconds. If it does not come back, anyone may take it.

**Example:** Worker 1 takes job 7 and its computer dies. After 60 seconds worker 2 takes job 7 and finishes it.

## SKIP LOCKED

Two workers want job 7 at the same moment. Worker 1 locks the row. `FOR UPDATE SKIP LOCKED` tells worker 2
"act as if that row is not there", so it goes on to job 8 and does not stand in a queue.

**We tried it.** Without the check "is this job still free", 8 of 8 workers got the same job.

## The lease token

| Time | Worker 1 | Worker 2 |
|---|---|---|
| 0 s | Takes job 7, gets token `aaa` | |
| 1 s | Falls asleep (a long pause) | |
| 61 s | | Lease is over. Takes job 7, token `bbb` |
| 63 s | | Done: `WHERE id = 7 AND lease_token = 'bbb'` changes 1 row |
| 70 s | Wakes up, says "failed": `... = 'aaa'` changes **0 rows** | |

Without the token, worker 1 would turn a finished job back into a failed one.

## How long should a lease be?

Longer than the slowest work. One job makes at most two calls of 7 seconds, so 60 seconds is safe. The app
refuses to start if the lease is too short, because then every slow call would be done twice.

## Where

- Code: `JobRepository.claim`, `finish`, `retryAt`, `JobWorker.checkedLease`
- Proved by: `JobWorkerTest`
