# ADR-0004: Refund only when the ledger itself refuses a capture
Status: accepted · Date: 2026-12-25 · Task: M3.5

## Context
If the ledger will never accept a capture, the customer has paid for nothing and must get the money back. But a
wrong password or address in our settings also looks like "no", for every payment at once.

## Decision
Start the refund only for 400, 404 or 422 to a capture, and only if the answer has the ledger's own error
format (`application/problem+json`). Everything else keeps the job and logs the error.

## Alternatives rejected
- Every 4xx is a refusal. A typo in the password would refund all customers.
- Never refund by ourselves, ask staff. Safe, but the customer waits for a person, and the build prompt asks for
  a saga.

## Consequences
- If the real ledger one day answers a refusal in another format, we wait and log instead of refunding. That is
  the cheaper mistake: a late refund can be made, a wrong one cannot be taken back.
