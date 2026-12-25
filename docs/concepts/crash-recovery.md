# Crash recovery

A payment in an -ING state means "I asked and do not know the answer". Recovery finds payments that have
waited too long and asks the bank.

**Example:** User 1's capture times out. The payment stays `CAPTURING`. Some seconds later recovery asks
"what became of `pay_x:capture`?", the bank says "charged", and the payment becomes `CAPTURED`.

## The three answers

| The bank says | It means | We do |
|---|---|---|
| Approved or refused | It decided | Finish the payment |
| 404, never saw this key | Our request got lost | Send it again **with the same key** |
| Nothing, 500, or half an answer | We still do not know | Keep waiting, ask again later |

A timeout is **not** a failure. If we called it one, user 1 would have paid for an order marked "failed".

## Slow is not dead

Recovery may start while the first request is still waiting. Then two callers learn the same result.
Both call `PaymentFinisher.finish`, the guarded update lets one win, and the loser changes nothing.
Finishing also completes the shop's key. Otherwise the shop would hear "still in progress" for ever.

## Old news

A refund can be refused and tried again. News about try 1 must not end try 2, so `finish` compares the
attempt number, not only the state.

## Where

- Code: `PaymentRecovery.recover`, `PaymentFinisher.finish`, `BankAnswer`
- Proved by: `BankTroubleTest` (T3 and the rest)
