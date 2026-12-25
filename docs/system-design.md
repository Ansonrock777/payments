# Design: charge exactly once

The hard part of a payment is not the charge. It is not knowing. The bank may take the money and then not answer, and we
may crash at any moment. This page says how the parts work together. The why of each choice is in [DECISIONS.md](DECISIONS.md)
and the [ADRs](adr). The diagrams are in the [README](../README.md).

## Why "exactly once" is hard

A capture changes two things: our database and the bank. No transaction can hold both. So one of them is always first, and
the app can die in between. We cannot remove that gap. We can only make sure that somebody comes back and closes it.

## Four rules that make it work

| Rule | Example | What it prevents |
|---|---|---|
| Write down what you will do, then do it | The payment is CAPTURING before the bank is called | After a crash nobody knows that a call was made |
| The same request always has the same name | Every try to capture uses the bank key `pay_1:capture` | A second charge. The bank knows the name and gives its first answer again |
| A timeout is not a "no" | The payment stays CAPTURING until the bank says how it ended | Money taken for an order that we call failed |
| A change and its follow-up work are saved together | CAPTURED and the jobs for ledger and shop are one commit | A payment without a ledger entry |

**So who promises "once"?** The bank and we together. We may ask many times, and the bank must know that it is the same
question. If a bank did not recognise a repeated key, no design on our side could promise one charge.

## Who can finish a payment

Four different callers can bring the same news: the request itself, the bank's own message, the recovery job, and the next
try of the shop. All of them end in one method (`PaymentFinisher.finish`). It does one `UPDATE ... WHERE state = 'CAPTURING'`.
One caller changes the row and adds the jobs. The others change nothing and add nothing.

Example: the bank's message arrives while the request is still waiting. The message wins. The request then reads the saved
answer and gives it to the shop.

## When something is down

| What is down | What the customer sees | What happens later |
|---|---|---|
| Bank, no answer | "We are waiting" (202) | A job asks the bank, first after 10 s, then with growing gaps |
| Ledger | Nothing, the payment works | Jobs wait and never give up |
| The shop's server | Nothing | 8 tries with growing gaps, then staff can retry |
| Our app, in the middle | No answer | After the start the open jobs finish it. The shop asks again and gets the saved answer |
| Our database | An error | Nothing was sent to the bank, because transaction 1 comes first |

## What we accept

- **More steps.** Each payment has waiting states, a history and jobs. One transaction would be simpler, and wrong.
- **At least once for messages.** A shop can get the same webhook twice, so each has an ID to compare. If we die after sending
  and before writing it down, we cannot know better.
- **The ledger may be late.** For seconds, or longer if it is off. The end-of-day file shows if anything is missing.
- **A person for the rest.** When nothing more can be done automatically, the job is dead and red in the console. It is never
  thrown away.
- **Staff login by password on each request.** Simple, and fine for one laptop. A company would use single sign-on.

## Compared with Stripe and with Brandur's article

- **[Stripe](https://docs.stripe.com/api/idempotent_requests)** also saves the first answer under the key, refuses the same key
  with other values, and does not use up a key for a request that failed validation. Stripe removes keys after at least
  24 hours. We keep them, because this database stays small. If they are removed one day, the state of the payment still
  refuses a second capture (E18).
- **[Brandur's article](https://brandur.org/idempotency-keys)** cuts a request into steps around the calls to others, and a
  separate process finishes what was left. We do the same with two transactions and one job.

## At 100 times the load

1. **The ledger first.** It is the slowest part today, at 82 to 88 entries a second. It needs a cheaper login for services,
   and more than one shared row for deposits.
2. **Several copies of the app.** Jobs are ready for that. The rate limit must then live in one shared place.
3. **Old rows out of the way.** Split jobs and history by month, and remove old idempotency keys.
4. **Webhooks apart from the rest,** so that slow shops cannot use up all workers.

None of this is built, and none is needed for one laptop.
