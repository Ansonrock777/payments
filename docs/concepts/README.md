# Concept notes

One short note per idea. Each has the same parts: the idea, an example, where it is in the code and
the test that proves it. Algorithms also have a hand trace, the Big-O and their limits.

Drafts by Claude, to be rewritten by Anson.

## Reading order

Read a note, open the code it names, then try its questions in [EXPLAIN-BACK.md](../EXPLAIN-BACK.md).

**1. The heart: read these first**

- [State machine](state-machine.md): which state may follow which
- [Idempotency](idempotency.md): the same request twice, one result
- [Two transactions](two-transactions.md): why the bank is called between two commits
- [Guarded update](guarded-update.md): two callers, one winner
- [Crash recovery](crash-recovery.md): who finishes a payment after a crash

**2. Work that happens later**

- [Outbox](outbox.md): the to-do note is saved with the change
- [Leases and skip locked](leases-and-skip-locked.md): one job, one worker
- [At least once delivery](at-least-once-delivery.md): why a message can come twice
- [Backoff and dead jobs](backoff-and-dead-jobs.md): waiting longer each time, and when to stop
- [Saga](saga.md): undo when a later step says no
- [Voiding a hold](voiding-a-hold.md): letting go of held money
- [Backlog](backlog.md): work arrives faster than it is done

**3. Algorithms written by hand**

- [Heap](heap.md): the next due job in O(log n)
- [Scheduler](scheduler.md): sleeping until exactly then
- [Topological sort](topological-sort.md): the right order, and finding circles
- [LRU cache](lru-cache.md): answers without the database
- [Token bucket](token-bucket.md): limits that allow a burst
- [Sliding window](sliding-window.md): limits that do not

**4. Trust**

- [Signed webhooks](signed-webhooks.md): proving who sent a message
- [Bank callbacks](bank-callbacks.md): the same, in the other direction
- [Storing secrets](storing-secrets.md): hash what you compare, encrypt what you need again
- [Audit log](audit-log.md): who did what

**5. How we know that it works**

- [Fault injection](fault-injection.md): a bank that breaks on command
- [Crash testing](crash-testing.md): killing the real app
- [End of day](end-of-day.md): comparing with the bank's file
- [Staff console](staff-console.md): showing the time nobody knew
