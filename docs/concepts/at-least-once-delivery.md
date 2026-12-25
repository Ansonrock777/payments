# At-least-once delivery

Over a network you can choose "maybe lost" or "maybe twice". "Exactly once" does not exist. We choose
"maybe twice" and make the second time harmless.

**Example:** We tell the ledger "₹499 for shop 1". It writes it down, but its "OK" gets lost. We cannot know,
so we say it again. The ledger sees the same key and answers "I have that already".

| Who receives | How it notices a repeat |
|---|---|
| Bank | `Bank-Key: pay_x:capture` |
| Ledger | `Idempotency-Key: pay_x:ledger:capture` |
| Shop (webhook) | The event `id` in the message. The shop keeps the IDs it has seen |

So "charged exactly once" is really: **at least once, plus somebody who ignores repeats.**

**Not in order either.** "Refunded" may reach the shop before "captured" if the first try of "captured" failed.
The message carries the state and the time, so the shop can tell.

## Where

- Code: `LedgerClient`, `WebhookJob`, `demo-shop/DemoShop.java` (`seen`)
- Proved by: `LedgerJobsTest`, `DemoShopTest`, and with the real ledger `RealLedgerTest` (`-Pe2e`)
