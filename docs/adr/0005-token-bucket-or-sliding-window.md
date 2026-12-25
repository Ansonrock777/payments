# ADR-0005: Token bucket or sliding window
Status: accepted · Date: 2026-12-25 · Task: M5.2

## Question

One shop must not slow down the others. Which rule decides that a shop sends too much?

## Options

**Token bucket.** A shop has a bucket with 100 tokens and gets 50 new ones a second. Each request takes one.
Example: a shop that was quiet may send 100 at once, for a sale that starts at 9:00. After that 50 a second.

**Sliding window.** At most N in any one second. It remembers the time of every request.
Example: with N = 50, a sale that starts at 9:00 gets 50 through in the first second and not one more.

## Measured

JMH, average time for one decision. AMD Ryzen 5 5600H laptop, 12 threads, Windows 11, Java 25.0.5, 2 runs x 5 rounds of
1 second. Smaller is better.

| | Bucket | Window |
|---|---|---|
| One thread, mostly refused | 37 ns | 32 ns |
| One thread, all allowed | 34 ns | 43 ns |
| 8 threads want the same shop, mostly refused | 465 ns | 434 ns |
| 8 threads want the same shop, all allowed | 430 ns (+-70) | 614 ns |
| New memory for each allowed request | 0 bytes | 24 bytes |

Repeat it: `.\mvnw.cmd test -Pbench -pl payment-api` (about 2 minutes, close other programs first).

**Speed does not decide this.** One request to our API takes milliseconds. Both answer in less than a thousandth of
that, and the window is even a little faster when it says no.

## Decision

Token bucket.

- **Bursts are normal for a shop.** The bucket allows them and still holds the average.
- **Memory is always the same:** two numbers for each shop. The window keeps the time of every request it let through.

## The price

- In its first second a shop can send 150 requests (100 + 50). "Never more than 50 in any second" is not promised.
- The buckets live in the memory of one app. After a restart they are full, and two copies of the app allow twice as much.

## When to decide again

If we need an exact promise ("the bank takes at most 50 a second from us"), the window is the right tool. It is written
and tested. For many copies of the app, the numbers must move to a shared store.
