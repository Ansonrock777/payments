# Idempotency across a network call

Doing the same request twice has the same effect as doing it once. The caller sends a key, and we
remember what we answered for that key.

**Example:** User 1 taps "Pay ₹499" and the phone loses its signal. The shop sends the request again with
the same key. We find the key and send back the first answer. The bank is not called.

## Three layers, because each stops something else

| Layer | Stops | Without it |
|---|---|---|
| `Idempotency-Key` from the shop, unique per shop | The same request twice | User 1 pays twice after a retry |
| Guarded update on the payment | Two *different* requests for one payment | Two staff members press "capture" with two keys: 2 charges |
| Fixed bank key `pay_x:capture` | *Our own* retry after a crash or timeout | Recovery sends it again: 2 charges |

**We tried it.** With all three taken out, ten repeats charged the customer up to 10 times. With only the
last two taken out, two keys charged twice. With a new bank key in recovery, a timeout charged twice.

## Trace: ten identical captures at once

| Step | Request 1 | Requests 2 to 10 |
|---|---|---|
| 1 | Inserts the key. New | Insert the same key and have to wait |
| 2 | AUTHORISED to CAPTURING, commit | Wake up: the key exists. A **new statement** reads its row |
| 3 | Calls the bank | Key still in progress: **409**, `Retry-After: 1` |
| 4 | CAPTURED, saves the answer under the key | Asking again now gives the saved answer, `Idempotent-Replayed: true` |

## Details that are easy to get wrong

- **Same key, other data:** we store a hash of the values and answer 409. The operation is part of the
  hash, so a capture's key cannot be used for a refund.
- **Hash the values, not the text:** `{"a":1,"b":2}` and `{"b":2, "a":1}` are the same request.
- **A refused request must not use up the key.** Both 400 and "wrong state" roll the key back.
- **"We do not know yet" is never saved as the answer.** Only a final result is.
- **The saved answer is text, not JSONB.** Postgres would reorder JSONB, and a replay must be byte for byte
  the same.

## Limit

Keys are kept for ever here. A real service deletes old ones. Even then the payment's own state would
refuse a second capture.

## Where

- Code: `IdempotencyKeys`, `PaymentService.carryOut`, `BankKey`
- Proved by: `ChargeOnceTest` (T1, T2), `IdempotencyTest`
