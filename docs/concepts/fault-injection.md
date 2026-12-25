# Fault injection

Break things on purpose, at a moment the test chooses, and see if the money is still right.

**Example:** The test tells the bank "charge user 1, then do not answer". It then counts the charges **at the
bank**: 1.

| Fault | What the bank does | What it imitates |
|---|---|---|
| `REFUSE` | Says no | Not enough money |
| `TIMEOUT` | Does nothing, never answers | Request lost on the way |
| `DO_THEN_TIMEOUT` | Charges, never answers | Reply lost on the way back |
| `DO_THEN_CUT` | Charges, sends half an answer | Connection breaks |
| `DO_THEN_HOLD` | Charges, answers when the test says so | A slow bank |
| `ERROR` | Does nothing, answers 500 | A bug at the bank |

From our side `TIMEOUT` and `DO_THEN_TIMEOUT` look **exactly the same**. That is why a timeout means "unknown".

- **Chosen, not random:** a failing test fails again the next time, so it can be fixed.
- **A real process:** the tests start the real bank, so timeouts and cut connections are real ones.
- **Limit:** the bank keeps everything in memory and forgets it on a restart. A real bank would not.

## Where

- Code: `fake-bank/` (`Fault`, `Faults`, `Bank`), `FakeBankServer` in the tests
- Proved by: `BankTest`, `BankTroubleTest`
