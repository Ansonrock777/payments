# Saga

When step 2 can never work, undo step 1 with a new step. There is no rollback between two companies.

**Example:** The bank took ₹499 from user 1. The ledger says "that shop account does not exist" and always will.
So we tell the bank to give user 1 the ₹499 back.

```
bank: capture  ->  ledger: refused for good  ->  bank: refund
```

## When exactly?

| The ledger says | Saga? | Why |
|---|---|---|
| 400, 404 or 422 to a capture | **Yes** | It understood us and said no |
| No answer, 5xx, 429 | No | It is off or busy. That ends |
| 401, 403 | No | **Our** password is wrong. Refunding every customer because of our typo would be a disaster |
| 404 that does not come from the ledger | No | Our address for it is wrong |
| 409 | No | A bug on our side. A person must look |
| 422 to a **refund** | No | The bank has already paid the customer back. Undoing that means charging again |

## Details

- The saga is a job. It runs until the customer really has the money: refused, no answer, crash, it goes on.
- If the shop has already refunded by itself, the saga sees `REFUNDED` and does nothing.
- The ledger never got the capture, so it must not get the refund either. The waiting refund entry is
  cancelled, and no new one is made. Starting the saga and finishing a refund lock the same payment row, so
  neither can slip past the other.

## Where

- Code: `LedgerCaptureJob`, `PaymentJobs.startSaga`, `SagaRefundJob`, `BankSteps.undo`
- Proved by: `LedgerJobsTest`, `RealLedgerTest.anAccountThatDoesNotExistStartsTheSaga`
- Decision: [ADR-0004](../adr/0004-when-to-run-the-saga.md)
