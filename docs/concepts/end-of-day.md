# End of day

After midnight the bank sends a list of all money that moved. We give it to the ledger, and the ledger checks that both
say the same.

**Example:** User 1 paid 499 rupees and user 2 got 100 back. The bank's file has the lines +49900 and -10000. The
ledger finds the same two entries: 2 matched, 0 breaks.

## Three jobs, one after the other

| Job | Does | If it goes wrong |
|---|---|---|
| `FETCH_STATEMENT` | Gets the bank's file | Tries again |
| `UPLOAD_STATEMENT` | Gives it to the ledger and keeps its number | Tries again; 409 means dead |
| `RECONCILE` | Asks the ledger to compare | Tries again |

They are linked with `job_dependencies`, see [topological sort](topological-sort.md).

## Edge cases

| Case | What goes wrong | What we do |
|---|---|---|
| A payment at 00:00 in India (E39) | It is still "yesterday" in UTC | Days are cut in `Asia/Kolkata`, everywhere |
| We die after the upload, before its number is saved (E48) | The second try gets 409, without the number | Dead, with a clear message. Staff compares it in the ledger |
| A ledger job is only late (E49) | It would look like a missing entry | Wait until this day's bank and ledger jobs are finished |
| Nothing moved | The ledger refuses an empty file | Done, with 0 matched |
| The app is off at midnight | The day would be skipped | We check every hour. The same day is only ever added once |

## Limits

- The ledger takes at most 10,000 lines and 1 MB for each file.
- A payment that was undone because the ledger refused it ([saga](saga.md)) is in the bank's file but not in the ledger.
  That is a real break, for staff to explain.
- An entry of the next day can show up as "missing at the bank" until the next day's file comes. The ledger then closes it.
- If we die between "compare" and saving the result, the second comparison counts only what is new. The ledger's own
  list is always complete.

## Where

- Code: package `endofday`, `Bank.statement` in the fake bank, `V9__bank_days.sql`
- Proved by: `EndOfDayTest`, `BankStatementTest`, `RealLedgerDayTest` (T10, with the real ledger)
