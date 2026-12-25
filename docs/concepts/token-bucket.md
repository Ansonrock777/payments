# Token bucket

Every shop has a bucket of tokens. A request takes one token, and the bucket slowly fills up again. Empty means:
"429, wait a moment".

**Example:** The bucket of shop 1 holds 3 tokens and gets 2 new ones a second. Shop 1 sends 10 requests at once: 3 go
through, 7 get a 429. Half a second later there is 1 token again. Shop 2 notices nothing, it has its own bucket.

## Hand trace (holds 3, gets 2 a second)

| Time | Added since last time | Tokens before | Answer | Tokens after |
|---|---|---|---|---|
| 0.0 s | - | 3 | yes | 2 |
| 0.0 s | 0 | 2 | yes | 1 |
| 0.0 s | 0 | 1 | yes | 0 |
| 0.0 s | 0 | 0 | **wait 0.5 s** | 0 |
| 0.5 s | 1 | 1 | yes | 0 |
| 60 s | 119, but only 3 fit | 3 | yes | 2 |

## How it works

Nobody fills buckets in the background. On each request we work out: time since the last one x tokens a second.

**Big-O:** O(1) time. Two numbers of memory for each shop, no matter how many requests come.

## Edge cases

| Case | What goes wrong | What we do |
|---|---|---|
| Nothing happens for a year (E34) | The multiplication does not fit in a `long` and turns negative | Ask first "is it full by now?" and only multiply if not |
| The clock is set back (E34) | Negative time takes tokens away | Less than 0 counts as 0, and we go on from the new time |
| 1/3 of a token | Rounding loses a bit on every request | Count in billionths of a token: whole numbers only |
| Two requests at the same instant | Both take the last token | One lock per bucket. The clock is read inside it |

## Limits

- A full bucket and then the steady rate: in the first second a shop can send `burst + perSecond` requests.
- Every copy of the app counts for itself. With 3 copies a shop gets 3 times as much.
- The API key is looked up before the bucket is asked, because the key tells us whose bucket it is. So a flood still
  costs one small query for each request.

## Where

- Code: `TokenBucket`, `ShopLimits` (one for each shop), used in `ApiKeyFilter`
- Settings: `payments.rate-limit` in `application.yml`
- Proved by: `ShopLimitsTest` (T8), `RateLimiterTest` (compared with an exact version that uses `BigInteger`)
