# Two transactions around the bank call

Write down what you are about to do, do it, then write down how it went. The bank is called in the
middle, with no transaction open.

**Example:** Before you phone the bank you write "asking the bank about user 1" on a note. If you faint
during the call, whoever finds the note knows what to check.

```
transaction 1:  save the key, AUTHORISED -> CAPTURING      (the note)
no transaction: call the bank with key pay_x:capture
transaction 2:  CAPTURING -> CAPTURED, save the answer
```

## Why not one big transaction?

1. **A rollback cannot un-charge.** The bank charges, our database fails, everything rolls back, and we have
   no trace of the charge.
2. **Waiting holds a connection.** We have 10 database connections. If 12 captures wait for a slow bank
   inside a transaction, nobody else can even read a payment.

`BankClient` throws if somebody calls it inside a transaction. The test holds 12 captures at the bank and
checks that another payment still works.

## What if the app dies?

| Dies | State afterwards | What happens |
|---|---|---|
| Before transaction 1 commits | Nothing changed | The shop tries again |
| Between 1 and 2 | CAPTURING | Recovery asks the bank and finishes |
| After 2, before the reply | CAPTURED, answer saved | The shop tries again and gets the saved answer |

## Where

- Code: `PaymentService.carryOut`, `BankClient.refuseInsideTransaction`
- Proved by: `ChargeOnceTest.aSlowBankDoesNotUseUpTheDatabaseConnections`
- Decision: [ADR-0001](../adr/0001-two-transactions-around-the-bank-call.md)
