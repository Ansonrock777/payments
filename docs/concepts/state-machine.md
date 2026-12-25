# State machine

A payment is always in one state, and a table says which state may come next.

**Example:** User 1's payment is `CAPTURED`. It can go to `REFUNDING`, but never back to `CREATED`.

## The table

```
CREATED -> AUTHORISING -> AUTHORISED -> CAPTURING -> CAPTURED -> REFUNDING -> REFUNDED
               |            |   ^           |           ^            |
               v            v   |           v           +--refused---+
             FAILED       VOIDING         FAILED
                            |
                            v
                          VOIDED
```

A state ending in **-ING** means "I asked the bank and do not know the answer yet".

## Trace

User 1 asks to capture a payment that is still `CREATED`.

1. Look up the row for `CREATED`. It says: `AUTHORISING`.
2. Is `CAPTURING` in it? No.
3. Refused. Nothing reaches the database.

## Cost and limits

- **O(1)**: one look in a table, however many payments exist.
- The table only says what is *allowed*. It does not stop two callers doing the same allowed move at
  once. That is the job of the [guarded update](guarded-update.md).

## Where

- Code: `payment/algorithm/PaymentState.java`
- Proved by: `PaymentStateTest` checks all 100 pairs against a list written by hand.
