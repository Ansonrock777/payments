# ADR-0001: Two transactions around the bank call
Status: accepted · Date: 2026-12-25 · Task: M2.3

## Context
A capture changes our database and moves money at the bank. No transaction can cover both. The bank may
take seconds, may charge and then not answer, and we may crash at any moment.

## Decision
Transaction 1 saves the idempotency key and moves the payment to a waiting state. Then we call the bank
with a fixed key and no transaction open. Transaction 2 saves the result.

## Alternatives rejected
- One transaction around everything. A rollback cannot un-charge, and 10 waiting captures would use up all
  10 database connections. We tried it: the slow bank test fails.
- Call the bank first, then save. If we die in between, we never knew about the charge.
- Put the bank call in a background job too. It works, but the shop would always have to ask again for the
  result, even when the bank answers in 50 ms.

## Consequences
- Every operation has a waiting state, and something must look after payments stuck in one (recovery).
- The bank has to recognise a repeated key. Without that, no design on our side can promise one charge.
- We would change this if the bank only answered through callbacks. Then a job would fit better.
