# Voiding a hold

Approving a payment only **holds** the money. Capturing takes it. A void lets the hold go again.

**Example:** User 1 orders shoes for ₹499. The bank holds ₹499. The shop finds no shoes left and cancels,
so user 1 can spend the money again. Nothing was ever taken, so there is nothing to refund.

| | Void (cancel) | Refund |
|---|---|---|
| Possible in state | `AUTHORISED` | `CAPTURED` |
| Was money taken? | No | Yes |
| Ledger entry | None | A withdrawal |

A cancel and a capture may arrive together. Both start from `AUTHORISED`, so the guarded update lets only
one through.

## Where

- Code: `BankOperation.VOID`, `POST /payments/{id}/cancel`
- Proved by: `CancelTest`
