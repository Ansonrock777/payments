# Crash testing

Do not hope that a crash is harmless. Crash on purpose, at every step, and count the money.

**Example:** The app is told "die right after the bank has charged". It really dies: the whole process stops in the
middle, like a power cut. We start it again, the shop repeats its request, and the bank must have charged once.

## The nine moments (T4)

| The app dies | What is saved | What saves us |
|---|---|---|
| Before the first commit (capture, or approval's second commit) | Nothing of this step | The shop asks again, or recovery asks |
| Before the bank is asked | CAPTURING and a "check" job | Recovery: the bank never saw the key, so we send it |
| After the bank has charged | CAPTURING and a "check" job | Recovery: the bank says "approved" |
| Before the second commit | CAPTURING and a "check" job | Same. The half-written result was rolled back |
| After it, before the reply | CAPTURED and the answer | The shop asks again and gets the saved answer |
| With a job claimed | The job, borrowed | The lease runs out |
| After the ledger wrote the entry | The job, borrowed | It runs again. The ledger knows the key |
| After the shop was told | The job, borrowed | It runs again. Same event ID |

## The long run

80 payments at once. The bank breaks 4 calls in 10 and sends its messages late, twice or never. The ledger fails 1 in 5.
We pull the plug twice. At the end the bank, our database and the ledger must agree on **every** payment.

The faults come from a **seed** (a start number), so a failing run can be repeated:
`.\mvnw.cmd verify "-Dit.test=LongRunIT" "-Dlongrun.seed=948700"`

## Why a real process?

An exception in a test still runs `finally` blocks and closes connections politely. A power cut does not.
`Runtime.halt` does not either.

## Where

- Code: `CrashPoints` (does nothing without the `fault-test` profile), `Chaos` in the fake bank
- Proved by: `CrashIT` (T4), `LongRunIT`
