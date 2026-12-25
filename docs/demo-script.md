# Demo script (3 minutes)

`scripts/demo.ps1` does the work and waits for Enter between the steps. You only talk. It really stops containers. If
something goes wrong it stops with an error, so it is also a test. Without the talking it needs about one minute.

## Before

```powershell
docker compose --profile app up -d --build
```

For step 5, in a second terminal in `ops-console`:

```powershell
npm run dev
```

Open `http://localhost:3001` and sign in as `staff` before you record, so the password is not in the video.
Then start:

```powershell
powershell -ExecutionPolicy Bypass -File scripts/demo.ps1
```

## What to say

| Time | Step | Say |
|---|---|---|
| 0:00 | 1. The same capture twice | "The shop did not get our answer, so it asks again with the same key. It gets the saved answer. The bank charged once." |
| 0:30 | 2. The bank does not answer | "The bank took the money and went silent. We do not say failed, because we do not know. Ten seconds later we ask, and finish the payment." |
| 1:00 | 3. We kill the app | "The money is gone from the card, and the app is dead. In the database it says CAPTURING. After the start a job finds it and asks the bank. Nobody had to repair anything." |
| 1:35 | 4. The ledger is off | "Customers still pay. The entries wait in our own database. The ledger comes back, and they are written once each." |
| 2:10 | 5. The timeline | "This is order-2 for a person in support. The dashed line is the time in which nobody knew." |
| 2:35 | 6. The money agrees | "Bank, payments and ledger show the same sum. That is the whole point of the project." |

## Questions that may come

- **"What if the bank has no such keys?"** Then nobody can promise one charge. We could only ask first and hope.
- **"Why not one transaction?"** A rollback cannot un-charge the customer, and waiting for the bank would hold a database
  connection.
- **"Why does the demo turn the bank's own messages off?"** Normally the bank also tells us the result, and steps 2 and 3
  would be over at once. The demo shows the harder case, in which that message is lost too.
