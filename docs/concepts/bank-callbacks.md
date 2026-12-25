# Messages from the bank (callbacks)

The bank also tells us results by itself. The message may come twice, too late, or before the answer to our own call.

**Example:** We ask "capture user 1", the connection breaks, and one second later the bank's message says
"capture: approved". Now we know, without having to ask.

## Three ways to learn one result

| Way | When |
|---|---|
| The answer to our call | Almost always |
| The bank's message | The answer got lost |
| Recovery asks | Both got lost |

All three call `PaymentFinisher.finish`. The guarded update lets the first one win. The others change nothing.

## The trap: a late message during a refund

A refund may legally go back: `REFUNDING -> CAPTURED` (the bank refused it). Now an old "capture approved" arrives late:

| We look at | We think | Result |
|---|---|---|
| The state it leads to: "is now CAPTURED" | Legal move from REFUNDING | **Wrong.** The refund looks refused while the money is on its way |
| The operation: `pay_x:capture` | We are not capturing now | Ignored. Right |

**We tried it.** Matching on the state turned the old capture message into "the refund is done".

## Is it really the bank?

There is no login. The signature proves it, checked on the raw bytes **before** anything is read: see
[signed webhooks](signed-webhooks.md). Event IDs are stored, so the same message is dealt with once.

## Where

- Code: `BankCallbackController`, `BankEvents`, `BankKey.parse`, `V8__bank_events.sql`
- Proved by: `BankCallbackTest` (T5)
