# Signed webhooks

We send the shop a message, and a code that only somebody with the shared secret can make.

**Example:** User 2 sends the shop a fake "payment 7 is paid". User 2 does not know the secret, so the code is
wrong and the shop throws the message away.

```
Payments-Signature: t=1782400000,v1=<HMAC-SHA256 of "1782400000.<body>">
```

| Detail | Why |
|---|---|
| Sign the exact bytes | Writing the JSON again could change a space, and the code would not match |
| Sign the time too | Or somebody could record a real message and send it again next week |
| Refuse messages older than 5 minutes | Same reason |
| Compare with `MessageDigest.isEqual` | `equals` stops at the first wrong byte. That time tells an attacker how close the guess was |
| Every retry has a new time, but the same event ID | New: it stays fresh. Same: the shop sees that it is a repeat |

## Two more dangers

- **Redirects are never followed.** A shop's address could answer "go to `http://localhost/admin`" and make our
  server call itself (SSRF). Only staff may set the address.
- **Only 2xx is success.** A redirect or an error page means the shop has not heard us.

## Changing the secret

If a secret leaks, staff replace it. For 24 hours we sign with the new **and** the old one, so the header has two
`v1`. The shop accepts the message if one of them matches, and has a day to change over.

An **API key** has no such overlap: the old key stops at once. Whoever stole it could charge customers, and
that is worse than a shop that has to hurry.

## Where

- Code: `Signature`, `WebhookJob`, `MerchantService`, `demo-shop/DemoShop.java` (`isGenuine`)
- Proved by: `WebhookTest`, `DemoShopTest` (another program checks our signature)
