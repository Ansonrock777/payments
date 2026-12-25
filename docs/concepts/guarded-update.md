# Guarded update

Change the row only if it is still in the state you expect. The database lets one caller win.

**Example:** User 1 presses "capture" twice, very fast. Both requests see `AUTHORISED`. Both send:

```sql
UPDATE payments SET state = 'CAPTURING' WHERE id = 7 AND state = 'AUTHORISED'
```

## Trace

| Moment | Request 1 | Request 2 |
|---|---|---|
| 1 | Locks row 7 and changes it | Wants row 7, has to wait |
| 2 | Commits. Answer: **1 row changed** | Still waiting |
| 3 | Calls the bank | Wakes up. Postgres checks the `WHERE` again on the new row |
| 4 | | State is now `CAPTURING`. Answer: **0 rows changed** |

1 row means "you won". 0 rows means "somebody else moved it, go and look".

## Why not read first, then update?

Both requests would read `AUTHORISED`, both would decide "yes", and user 1 would be charged twice.
The check and the change have to be one step.

**We tried it.** With `AND state = :from` taken out, 10 of 10 threads "won", and a capture and a
cancel of the same payment both succeeded.

## Where

- Code: `PaymentRepository.move`
- Proved by: `GuardedUpdateTest`
- Source: Postgres docs, [Read Committed](https://www.postgresql.org/docs/current/transaction-iso.html):
  the `WHERE` clause is checked again on the updated row.
