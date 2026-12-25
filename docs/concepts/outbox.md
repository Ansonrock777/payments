# Outbox

Save the to-do note in the same transaction as the change. Then the note can never be forgotten.

**Example:** User 1's payment becomes `CAPTURED`. The same transaction adds two rows to `jobs`: "write it in
the ledger" and "tell the shop". If the power goes off one second later, the rows are still there.

## What goes wrong without it

| Way | If we die in the middle |
|---|---|
| Save, then call the ledger | Captured, but the ledger never hears |
| Call the ledger, then save | The ledger has money for a payment we know nothing about |
| **Save the change and the note together** | Nothing is lost. The note is worked off later |

Only the caller whose guarded update changed the row may add jobs. Otherwise the bank's reply and the
recovery would both add "write it in the ledger". A unique `dedupe_key` is the second safety net.

## The price

The job may run twice (we die after the work, before writing "done"). So the other side must recognise
repeats: see [at-least-once delivery](at-least-once-delivery.md).

## Where

- Code: `PaymentJobs`, `JobRepository.add` (refuses to run outside a transaction), `V6__jobs.sql`
- Proved by: `JobWorkerTest.aJobCannotBeSavedWithoutItsChange`, `LedgerJobsTest`
- Decision: [ADR-0002](../adr/0002-one-jobs-table.md)
