# Sliding window

Remember the time of every request. Before a new one: throw away the times that are older than one second, and count
the rest.

**Example:** At most 3 a second. User 1 sends at 0.0, 0.4 and 0.8. At 0.9 the answer is no. At 1.0 the first time is
one second old, falls out, and there is room again.

## Hand trace (3 in any 1 second)

| Time | Queue before | Falls out | Answer | Queue after |
|---|---|---|---|---|
| 0.0 | - | - | yes | 0.0 |
| 0.4 | 0.0 | - | yes | 0.0, 0.4 |
| 0.8 | 0.0, 0.4 | - | yes | 0.0, 0.4, 0.8 |
| 0.9 | 0.0, 0.4, 0.8 | - | **wait 0.1 s** | same |
| 1.0 | 0.0, 0.4, 0.8 | 0.0 | yes | 0.4, 0.8, 1.0 |

**Big-O:** O(1) **on average**. One call can throw away many old times, but each time is added once and thrown away
once. Memory is O(limit) for each shop.

## Bucket or window?

| | Token bucket | Sliding window |
|---|---|---|
| Promise | A steady rate, with bursts | Never more than N in **any** second |
| Memory for each shop | 2 numbers | Up to N times |
| Used here | Yes | No, only to compare. See [ADR-0005](../adr/0005-token-bucket-or-sliding-window.md) |

## Where

- Code: `SlidingWindow`
- Proved by: `RateLimiterTest.theWindowMatchesCountingAllOldRequests`
