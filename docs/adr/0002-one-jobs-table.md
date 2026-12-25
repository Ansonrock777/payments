# ADR-0002: One jobs table as outbox and scheduler
Status: accepted · Date: 2026-12-25 · Task: M3.1

## Context
After a capture we must tell the ledger and the shop, ask the bank about payments that hang, and let old holds
go after 7 days. None of it may be forgotten, and some of it has to wait.

## Decision
One Postgres table `jobs`. A row is written in the transaction of the change it belongs to and has a time when
it is due. Workers borrow rows with a lease.

## Alternatives rejected
- Kafka or RabbitMQ. A message broker is a second system that cannot join our transaction, so we would need an
  outbox table anyway. Out of scope in the build prompt.
- One table for the outbox and one for timed work. Same columns, same worker, twice the code.
- A timer that looks for payments in a waiting state (what M2 had). It asks about every payment each time,
  has no growing waits, and cannot say what is stuck and why.

## Consequences
- Jobs run at least once, so each must be safe to repeat.
- Every job costs a few writes in the main database. Fine here. With thousands per second we would look at a
  queue again.
