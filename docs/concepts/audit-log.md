# Audit log

A list of what staff did, which nobody can edit.

**Example:** User 1 adds a shop. One row says "staff, CREATE_MERCHANT, merchant 12, 14:03".

The row is saved in the **same transaction** as the action. If adding the shop fails, the row is gone
too, so the log can never claim something that did not happen. It never holds a secret.

- Code: `AuditLog` (`MANDATORY` means "refuse to run without a transaction"), `V4__audit_log.sql`
- Proved by: `MerchantApiTest.addingAShopLeavesAnAuditRow`
