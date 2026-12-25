# Research before the build (2026-12-25)

Two Haiku subagents read public sources before any code was written. This file keeps what
they found, what was checked, and what we did with it. Edge cases have their own file:
[EDGE-CASES.md](EDGE-CASES.md).

**How far to trust this.** "Checked" means the page was opened a second time and the claim was
found in it. "Read once" means one subagent opened the page. "Reasoning" means no source.
Adyen, Square, PayPal, Razorpay, Airbnb, Uber, Shopify and PCI DSS pages were not opened.

## Must-have features

| Feature | Verdict | Why | In the build prompt? | Source |
|---|---|---|---|---|
| Idempotency key, request hash, saved answer | Must | A shop that hears nothing will ask again | Yes | [Stripe](https://docs.stripe.com/api/idempotent_requests), checked |
| Rules for which answers are saved | Must | Stripe saves an answer only once the work has begun: not for failed validation or a clash with a running request | Not stated | same page, checked |
| How long keys are kept | Must | Stripe removes keys after at least 24 hours | Not stated | same page, checked |
| Cancel a payment that was never captured | Must | The customer's money is on hold until it is captured or released | **Missing** | [Stripe holds](https://docs.stripe.com/payments/place-a-hold-on-a-payment-method), checked |
| Authorisations that expire | Must | An online card hold usually lasts 7 days, then the money is released | **Missing** | same page, checked |
| Signed webhooks with a time limit | Must | Without a signature anyone can fake "you were paid" | Yes | [Stripe webhooks](https://docs.stripe.com/webhooks), read once |
| An event ID the shop can use to skip repeats | Must | Delivery is at least once | Yes, in the signed body | [Standard Webhooks](https://github.com/standard-webhooks/standard-webhooks/blob/main/spec/standard-webhooks.md), checked |
| Changing a webhook secret without downtime | Should | Sign with the old and new secret for a while | **Missing** | same page, checked |
| Replacing or revoking an API key | Should | A leaked key must be stoppable | **Missing** | [Stripe keys](https://docs.stripe.com/keys), read once |
| Request ID in every reply and log line | Must | Lets one payment be followed through the logs | Yes (copied from A) | [Stripe request IDs](https://docs.stripe.com/api/request_ids), read once |
| Audit log of staff actions | Should | Who pressed Retry, and when | **Missing** | [OWASP logging](https://cheatsheetseries.owasp.org/cheatsheets/Logging_Cheat_Sheet.html), read once |
| RFC 9457 errors | Should | One error shape for every client | Yes | [RFC 9457](https://www.rfc-editor.org/rfc/rfc9457.html), read once |
| Lists in pages | Should | A list with no limit gets slower every day | Not stated | [Stripe pagination](https://docs.stripe.com/api/pagination), read once |
| End-of-day reconciliation | Should | Finds mistakes that every other check missed | Yes | reasoning |

## Where the subagents were wrong or unclear

- One said the LRU cache could cause a double charge if it drops an entry early. It cannot here:
  the cache is only a copy, and a miss falls back to the row in Postgres (build prompt 7.1).
- One said our webhook signature leaves out the event ID. Our event ID is inside the body, and the
  whole body is signed, so it is covered.
- One listed RFC 9457 errors and request IDs as missing. Both are in the build prompt.
