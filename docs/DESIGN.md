# Design: the staff console

This file decides how the console looks and behaves. **The screens in `ops-console/` are built from
it, not the other way round.** If a screen needs something that is not here, change this file first.

Where it came from: build prompt section 8, the ledger's review page, and research by two Haiku
subagents on 2026-12-25 (sources at the end).

## 1. The job

One person on the staff of a payment company opens this when a shop calls and says "my customer
paid, but your system says nothing". The console answers one question:

> What happened to this payment, and is anything stuck?

It is a tool that is open all day. It is not a landing page and it does not sell anything.

## 2. The one memorable idea: you can see the not-knowing

Most payment screens show only what is known. This project is about the moment when **nobody knows**:
we asked the bank for the money and heard nothing back. So that is what the console draws.

- Time we **know** about is a solid line.
- Time we **do not know** about is a dashed line, in the waiting colour, with words beside it.
- The dashed part is **longer when the wait was longer**. A person sees "this one hung for a while"
  before reading a single number.

Everything else on every screen stays quiet so that this stands out.

## 3. Principles

1. **Words first, code second.** "Waiting for the bank", then `CAPTURING` in small mono text.
2. **Colour is never alone.** Every colour has a mark with its own shape and a word.
3. **Nothing decorates.** No cards in a grid, gradients, shadows, big number tiles or icons for show.
4. **Never show old data as new.** If a refresh fails, keep the data and say how old it is.
5. **A sibling of the ledger.** Same paper, ink and typefaces. Blue instead of green.

## 4. Colour

| Token | Light | Dark | Used for |
|---|---|---|---|
| `paper` | `#F6F7F5` | `#121715` | Page |
| `surface` | `#FFFFFF` | `#1A201E` | Tables, fields |
| `ink` | `#1C2321` | `#E3E8E5` | Text |
| `ink-muted` | `#56605C` | `#A3ADA8` | Second-rank text |
| `field` | `#7D8682` | `#7D8884` | Borders of inputs and buttons |
| `rule` | `#D9DEDB` | `#2E3633` | Thin lines between rows. Never carries meaning |
| `accent` | `#1F4E8C` | `#8DB4F0` | Links, main button, selected filter, focus ring |
| `accent-ink` | `#FFFFFF` | `#0D1412` | Text on the accent |
| `done` / `done-soft` | `#2D6A3E` / `#E4EFE6` | `#8FC79A` / `#1E2E22` | Finished well |
| `waiting` / `waiting-soft` | `#8A4A00` / `#F7EBD9` | `#F0A55B` / `#3A2A18` | We do not know yet |
| `failed` / `failed-soft` | `#B3261E` / `#F8E1DF` | `#F2877F` / `#3A1F1D` | The bank said no |
| `dead` / `dead-soft` | `#55505E` / `#E9E7EE` | `#B9B4C6` / `#2A2731` | We gave up. A person is needed |

**Measured contrast (WCAG 2.2).** Text needs 4.5 to 1, marks and borders need 3 to 1. All pass.

| Pair | Light | Dark |
|---|---|---|
| ink on surface | 16.01 | 13.35 |
| ink-muted on surface | 6.51 | 7.17 |
| accent on surface | 8.31 | 7.81 |
| accent-ink on accent | 8.31 | 8.81 |
| done on done-soft | 5.49 | 7.35 |
| waiting on waiting-soft | 5.83 | 6.72 |
| failed on failed-soft | 5.24 | 6.13 |
| dead on dead-soft | 6.36 | 7.26 |
| field on surface | 3.75 | 4.51 |

Dead is grey-violet on purpose, not red. "Failed" is a normal ending: the bank said no, and nobody has
to act. "Dead" means our own work stopped and a person has to act. If both were red, staff would
stop looking.

## 5. The marks

A mark is 10 px and sits before the word. The shape differs, so it works in black and white.

| Meaning | Shape |
|---|---|
| Done | Filled circle |
| Waiting | Ring with a dashed edge, the same dash as the timeline |
| Failed | Filled square with a cross cut out |
| Dead | Ring with a bar through it |
| Neutral (started, approved, cancelled) | Plain ring |

## 6. Words for each state

| State | Shown as | Mark |
|---|---|---|
| `CREATED` | Started | Neutral |
| `AUTHORISING` | Waiting for the bank to approve | Waiting |
| `AUTHORISED` | Approved, not yet taken | Neutral |
| `CAPTURING` | Waiting for the bank to take the money | Waiting |
| `CAPTURED` | Money taken | Done |
| `REFUNDING` | Waiting for the bank to refund | Waiting |
| `REFUNDED` | Refunded | Done |
| `VOIDING` | Waiting for the bank to cancel | Waiting |
| `VOIDED` | Cancelled, never taken | Neutral |
| `FAILED` | Bank said no | Failed |
| Job `DEAD` | Stopped, needs a person | Dead |

In the payments list, waiting states are shortened to "Waiting for the bank", because the small
state name beside it already says which kind.

Causes in the timeline: `API` is "The shop asked", `CALLBACK` is "The bank told us", `RECOVERY` is
"We asked the bank again", `SAGA` is "The ledger refused, so we gave it back", `EXPIRY` is "Nobody
took it in time". The cause is shown on the first step and on every waiting step that somebody
started. "Waiting for the bank to approve" shows none, because it is the same request as "Started".

Two steps go backwards, and there the usual words would confuse:

| Step | Shown as |
|---|---|
| `REFUNDING` to `CAPTURED` | The bank refused the refund |
| `VOIDING` to `AUTHORISED` | The bank refused to cancel |

**Background work.** Names of the jobs, and what is said about each one:

| Job | Shown as |
|---|---|
| `CHECK_BANK` | Ask the bank again |
| `LEDGER_CAPTURE` | Write the payment into the ledger |
| `LEDGER_REFUND` | Write the refund into the ledger |
| `WEBHOOK` | Tell the shop |
| `SAGA_REFUND` | Give the money back |
| `EXPIRE_HOLD` | Let go if nobody takes the money |
| `FETCH_STATEMENT` | Fetch the bank's file |
| `UPLOAD_STATEMENT` | Hand the bank's file to the ledger |
| `RECONCILE` | Compare the bank with the ledger |

| Job state | Shown as |
|---|---|
| `READY`, never tried | "Starts 14:06:12" |
| `READY`, tried before | "Try 3 of 8 at 14:06:12", or "Try 3 at ..." if we never give up |
| `RUNNING` | "Running now" |
| `DONE` | "Done 14:06:12" |
| `CANCELLED` | "Not needed any more" |
| `DEAD` | Dead mark, "Stopped, needs a person", and a link to Dead jobs |

## 7. Type and spacing

- **IBM Plex Sans** for words, 400 and 500, and 600 for the page title. **IBM Plex Mono** for
  amounts, IDs and state names only. It is not used to make labels look technical.
- Sizes: page title 24/32, section title 16/24, body and tables 14/20, small 12/16. Nothing smaller.
- Sentence case everywhere. No all-caps labels.
- Spacing steps: 4, 8, 12, 16, 24, 32, 48. Page width at most 1120 px, left-aligned.
- Table rows are 32 px high with 12 px at each side. On touch screens they are at least 44 px.
- Buttons and filters are 32 px high. Nothing clickable is smaller than 24 by 24 px.
- Corners are square and lines are 1 px, like the ledger.
- Amounts: right-aligned, `tabular-nums`, `Intl.NumberFormat('en-IN', INR)`, one tested helper.
  It works from whole paise and never goes through a float.

## 8. Screens

### The frame

One slim line at the top of every screen, like the ledger's: "Payments" and "Dead jobs" as links, with
an accent line under the current one. On the right "Key shortcuts on", "Dark theme" and "Sign out" as
quiet buttons. Shortcuts can be switched off, because a person who controls the computer by voice can
press single keys by accident (WCAG 2.1.4). The first Tab reaches "Skip to content".

### Sign in

Title, user name, password, one button "Sign in". Wrong password: "That user name or password is
not right." The password stays in memory only, so a page reload signs out, and the page says so.

### Payments

```
Payments                                         3 waiting for the bank   1 dead job
----------------------------------------------------------------------------------
All   Waiting   Approved   Taken   Refunded   Cancelled   Failed
----------------------------------------------------------------------------------
Time           Shop      Reference   State                                 Amount
25 Dec 14:03   Shop 1    order-118   (- ) Waiting for the bank CAPTURING  ₹499.00
25 Dec 14:01   Shop 2    A-2291      (o) Money taken  CAPTURED          ₹1,250.00
----------------------------------------------------------------------------------
Updated 4 s ago                                                       Load older
```

- Newest first. The two counts are plain links: one sets the Waiting filter, the other opens Dead
  jobs. A count of zero is plain muted text, not a link.
- The filter is always visible, never inside a menu. The chosen one has an accent underline. It is
  kept in the URL, so a filtered list can be shared.
- Time is exact, because staff compare it with what a shop says on the phone. "4 min ago" is the
  hover title.
- The whole row opens the payment. The reference is the real link, for keyboards and screen readers.
- The header row sticks while scrolling and never covers the focused row.

### Payment detail

```
< Payments

₹499.00  order-118                                       (- ) Waiting for the bank
Shop 1                                                                   CAPTURING

What happened                                  Bank references
 o  14:03:02  Started                          Payment   bp_7f2a...
 |            The shop asked                   Capture   not yet
 o  14:03:02  Waiting for the bank to approve
 |
 o  14:03:02  Approved, not yet taken          Background work
 |  1 min 8 s                                  Tell the shop   try 2 of 8
 o  14:04:10  Waiting for the bank to          next 14:06:12
 :            take the money                   last error: connection refused
 :  Waiting for the bank for 42 s
 :  We will ask again by ourselves.
```

- The timeline is the main column. References and jobs sit beside it, and below it under 900 px.
- Work that failed and is tried again, and dead work, is in medium weight. The rest is quiet.
- An empty reference says "not yet". It is never blank.
- The first time shows the day too, and so does every time on a new day.
- The state in the header sits on its soft colour. This is the only place with a filled label.
- An unknown ID: "There is no payment with this ID."

### Dead jobs

```
Dead jobs
----------------------------------------------------------------------------------
Work               Payment     Last error                    Tries   Stopped
Tell the shop      order-117   Connection refused            8       25 Dec 13:40   [Retry]
```

- Oldest first: it has been waiting longest.
- Work that belongs to no payment, such as the bank's file, says "none" in the payment column.
- After a retry the row goes away, so the focus moves to the title.
- Empty: "No dead jobs. Nothing needs you."

## 9. The timeline, exactly

It is an ordered list built from `payment_history`. Each item has a mark, the time, the words, the
cause, and the line down to the next item.

**How long a gap is** counts on the server's clock, because the clock of a laptop can be wrong. A gap
under 1 s gets no words, because it is the normal case. Longer ones are shown as "42 s", "1 min 8 s", "2 h 5 min", "6 d 3 h".

**Height of a line.** `24 + 12 x log2(1 + seconds)` px, never more than 120. So 1 s is 36 px, 5 s is
55 px, and 60 s is 95 px. It uses a logarithm (each step is a doubling) because the waits run from
milliseconds to days, and a true scale would need a page a kilometre long.

**Solid** when the state above it is a known one. **Dashed** (2 px wide, 6 on, 4 off, `waiting`)
when the state above it ends in -ING.

| Situation | Words beside the dashed line |
|---|---|
| The bank answered in under 1 s | None. Too short to matter, and the line stays solid |
| It answered late, by itself | "The bank took 5 s." |
| Ended by `RECOVERY` | "The bank did not answer. We asked again and had the answer after 5 s." |
| Ended by `CALLBACK` | "The bank did not answer. It told us 5 s later." |
| Still waiting | "Waiting for the bank for 42 s. We will ask again by ourselves." |

These words come from the state, the cause and the two times, which the history table already has.
No extra data is needed.

**Screen readers** hear a list. The dashed part is its own sentence, for example "Not known for 42
seconds. The bank did not answer." The line itself is hidden from them. Only a change of state is
announced, never the ticking seconds.

## 10. Behaviour

- **Refresh:** every 3 s while something is waiting, every 15 s otherwise. It stops when the tab is
  hidden. No websockets.
- **Loading:** grey rows in the shape of the table, only on the first load. Later refreshes change
  nothing until the data is there.
- **Refresh failed:** the data stays. The footer says "Could not refresh. Showing 14:03:10." and
  keeps trying.
- **First load failed:** what failed, and a "Try again" button.
- **Empty filter:** "No payments are waiting." and a link "Show all".
- **Retry:** one click, no "are you sure". Every job is built to be safe to run twice, so a warning
  would teach staff to fear a safe button. The button is disabled and says "Retrying", then a toast
  says "Job queued again". If it fails, the toast says why and the row stays.
- **Keyboard:** `j` and `k` move, `Enter` opens, `Esc` goes back. They do nothing while typing in a
  field. The focus ring is 2 px of accent, 2 px away, and always visible.
- **375 px:** rows become two lines: reference and amount, then state and time. Nothing scrolls
  sideways. Filters wrap onto a second line.

## 11. Motion

Four movements, all short. Never `transition: all`.

| What | How |
|---|---|
| Button press | Scale 0.97, 150 ms, `cubic-bezier(0.23, 1, 0.32, 1)` |
| Hover and focus | Colour only, 120 ms |
| Loading rows | Slow fade, 1.2 s |
| A state changes while you watch | The new timeline item fades in, 150 ms |

With `prefers-reduced-motion`, scaling and the loading fade are off. The dashes never move: a moving
line would say "progress", and there may be none.

## 12. Accessibility (WCAG 2.2 AA)

- Contrast as measured above. Colour is never the only sign (1.4.1).
- Focus is visible (2.4.7) and not hidden under the sticky header (2.4.11).
- Targets are at least 24 by 24 px (2.5.8). On touch screens, links and buttons are 44 px high.
- Back in the list, the focus is on the payment that was open, so j, k and Tab go on from there.
- Real tables with captions and column headers, real links, real buttons.
- An axe check runs in the Playwright test, in light and dark.
- All text from the API is shown as text, never as HTML.

## 13. What we rejected

| Idea | Why not |
|---|---|
| Tiles with big numbers at the top | Two links in a sentence say the same and take one line |
| Red for dead jobs | It would look the same as a normal bank refusal |
| "Are you sure?" before Retry | The jobs are safe to repeat. The research suggested asking, because in other systems a rerun can repeat work |
| Waiting payments always on top | The order would jump while someone is reading. The Waiting filter does the job |
| An animated waiting line | It suggests progress that may not exist |

## 14. Check before calling a screen done

- [ ] Loading, empty, error and stale data all looked at, not only the happy case
- [ ] Light, dark and 375 px screenshots looked at
- [ ] Works with the keyboard alone
- [ ] Still makes sense in black and white
- [ ] Built with data from the failure tests, not made-up rows
- [ ] Nothing on the screen that this file does not mention

## Sources

Opened by the research subagents: Carbon on
[filtering](https://carbondesignsystem.com/patterns/filtering),
[status indicators](https://carbondesignsystem.com/patterns/status-indicator-pattern) and
[table density](https://carbondesignsystem.com/components/data-table/style);
[GOV.UK tags](https://design-system.service.gov.uk/components/tag/);
[Temporal's event history](https://docs.temporal.io/web-ui);
[Inngest runs and reruns](https://www.inngest.com/docs/platform/monitor/inspecting-function-runs);
[Sidekiq's dead set](https://github.com/sidekiq/sidekiq/wiki/Error-Handling);
MDN on [aria-live](https://developer.mozilla.org/en-US/docs/Web/Accessibility/ARIA/Reference/Attributes/aria-live)
and [reduced motion](https://developer.mozilla.org/en-US/docs/Web/CSS/Reference/At-rules/@media/prefers-reduced-motion);
W3C on [contrast](https://www.w3.org/WAI/WCAG22/Understanding/contrast-minimum),
[target size](https://www.w3.org/WAI/WCAG22/Understanding/target-size-minimum) and
[focus not obscured](https://www.w3.org/WAI/WCAG22/Understanding/focus-not-obscured-minimum).

Our own ideas, with no source: the dashed line, its height rule, the words for each state, the marks
and the motion timings. How Stripe, Adyen or Razorpay draw one payment's history was not found.
