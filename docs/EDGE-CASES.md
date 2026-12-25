# Edge cases

Every way we know this service can go wrong, what handles it, and the test that proves it.
Update this file in the same pull request as the test. **Status** is `todo` or the test's name.

**Origin:** `prompt` = named in the build prompt. `research` = added after the research of
2026-12-25. A link means a source describes the problem; no link means it is our own reasoning.

## Charging exactly once

| ID | What happens | What would go wrong | What handles it | Task | Origin | Status |
|---|---|---|---|---|---|---|
| E01 | The same capture arrives 10 times, in a row and at once | 10 charges | Idempotency key with a unique index (T1) | M2.3 | prompt | `ChargeOnceTest.T1_sameCaptureTenTimesInARowChargesOnce`, `ChargeOnceTest.T1_sameCaptureTenTimesAtOnceChargesOnce` |
| E02 | Two captures with different keys at the same moment | 2 charges | Guarded `UPDATE`: one wins (T2) | M2.3 | prompt | `ChargeOnceTest.T2_twoCapturesWithDifferentKeysAtOnceOneWins` |
| E03 | The bank charges, then the reply is lost | We call it failed, the customer has paid | A timeout keeps the -ING state; we ask the bank (T3) | M2.4 | prompt | `BankTroubleTest.T3_chargedButNoAnswerEndsCapturedAndChargedOnce` |
| E04 | The bank sends "200 OK", then the body is cut off | Same as E03 | An unreadable reply means "unknown", never "failed" | M2.4 | research | `BankTroubleTest.T3_chargedButNoAnswerEndsCapturedAndChargedOnce` |
| E05 | The app dies between any two steps | Stuck payment, or a second charge | Two transactions, recovery, fixed bank key (T4) | M4.2 | prompt | `CrashIT` (T4, 9 moments), `LongRunIT` |
| E06 | Recovery finds a payment while the first request is still waiting: slow, not dead | Two workers both finish it | One `finishCapture`; the bank's own idempotency key | M2.4 | research, [Brandur](https://brandur.org/idempotency-keys) | `BankTroubleTest.recoveryMayOvertakeARequestThatIsStillWaiting` |
| E07 | Two recovery workers pick the same payment | Work done twice | `SKIP LOCKED`, lease token, guarded `UPDATE` | M3.1 | research | `JobWorkerTest.manyWorkersWantOneJobAndOneGetsIt` |
| E08 | A capture and a refund arrive together | Refund of money never taken | State machine: only one move is legal from each state | M2.4 | research, [Postgres](https://www.postgresql.org/docs/current/transaction-iso.html) | `ChargeOnceTest.aCaptureAndARefundAtOnceNeverRefundMoneyThatWasNotTaken` |
| E09 | The bank says it never saw our key | We mark a payment failed that could still work | "Unknown" means send again with the same key | M2.4 | prompt | `BankTroubleTest.aRequestTheBankNeverSawIsSentAgain` |
| E10 | A second refund try reuses the refused key | The bank replays the refusal for ever | New key per attempt: `refund:<attempt>` | M2.4 | prompt | `BankTroubleTest.aRefusedTryCanBeTriedAgain` |

## Idempotency keys

| ID | What happens | What would go wrong | What handles it | Task | Origin | Status |
|---|---|---|---|---|---|---|
| E11 | Same key, different amount | The shop thinks the new amount was charged | Request hash compared, 409 | M2.2 | prompt | `IdempotencyTest.theSameKeyWithAnotherAmountIsRefused` |
| E12 | Same request, but the JSON fields are in another order or spaced differently | A false 409 | Hash the parsed fields, not the raw text | M2.2 | research | `IdempotencyTest.fieldOrderAndSpacesDoNotMatter` |
| E13 | The same key is used for a capture and then a refund | The refund gets the capture's answer | The operation is part of what we compare, 409 | M2.2 | research, [IETF draft](https://datatracker.ietf.org/doc/draft-ietf-httpapi-idempotency-key-header/) | `IdempotencyTest.aKeyUsedForACaptureCannotBeUsedForARefund` |
| E14 | A bad request (400) uses up the key | The shop fixes its typo and still gets the old error | Validation runs before the key is saved | M2.2 | research, [Stripe](https://docs.stripe.com/api/idempotent_requests) | `IdempotencyTest.aRefusedRequestDoesNotUseUpTheKey` |
| E15 | "The bank has not answered yet" is saved as the final answer | The shop never hears the real result | Only final results are saved as `DONE` | M2.4 | research, [Brandur](https://brandur.org/idempotency-keys) | `BankTroubleTest.T3_chargedButNoAnswerEndsCapturedAndChargedOnce` |
| E16 | Two requests insert the same key at once; the loser gets no row back | The code takes the wrong branch | After `ON CONFLICT DO NOTHING`, read again in a new statement | M2.2 | research, [Postgres](https://www.postgresql.org/docs/current/transaction-iso.html) | `IdempotencyTest.aRequestThatBumpsIntoAnUnfinishedInsertWaitsAndThenDecides` |
| E17 | Recovery finishes a payment but not its key | The shop gets 409 for ever | `finishCapture` also completes the key | M2.4 | prompt | `BankTroubleTest.T3_chargedButNoAnswerEndsCapturedAndChargedOnce` |
| E18 | A key is forgotten after it gets old, then used again | A second charge | The payment's state still refuses a second capture | M2.3 | research | `ChargeOnceTest.aNewKeyCannotCaptureAgain` |

## Bank messages

| ID | What happens | What would go wrong | What handles it | Task | Origin | Status |
|---|---|---|---|---|---|---|
| E19 | The same bank message twice, or in the wrong order | State goes backwards | Stored event IDs, guarded `UPDATE` (T5) | M4.1 | prompt | `BankCallbackTest.T5_theSameMessageTenTimesAtOnceCountsOnce`, `T5_anyOrderOfOldMessagesNeverMovesThePayment` |
| E20 | A late "capture succeeded" arrives during a refund | REFUNDING wrongly becomes CAPTURED | Match on operation and bank key, not on state | M4.1 | prompt | `BankCallbackTest.T5_aLateCaptureMessageDuringARefundChangesNothing` |
| E21 | A forged, old or unsigned message | Anyone can mark a payment as paid | HMAC, constant-time compare, 5 minute limit | M4.1 | prompt | `BankCallbackTest.aForgedOldOrUnsignedMessageIsRefused` |

## Background jobs

| ID | What happens | What would go wrong | What handles it | Task | Origin | Status |
|---|---|---|---|---|---|---|
| E22 | An old worker wakes up after its job was given away | It overwrites the new worker's result | Finish only with the matching `lease_token` | M3.1 | prompt | `JobWorkerTest.aWorkerThatLostItsLeaseCannotChangeTheResult` |
| E23 | The lease is shorter than the HTTP timeout | Every slow call is done twice | Start-up check: lease must be longer than the timeout | M3.1 | research | `JobWorkerTest.aLeaseShorterThanTwoSlowCallsStopsTheStart` |
| E24 | One job always throws an error | It blocks every job behind it | Each job fails alone; waits grow, then it is dead | M3.2 | research | `JobWorkerTest.aJobThatAlwaysFailsDoesNotStopTheOthers` |
| E25 | Everything fails at once, then retries at once | The bank is knocked over again | Backoff with jitter | M3.2 | research | `BackoffTest.jobsThatFailTogetherComeBackSpreadOut` |
| E26 | The ledger is off for 5 minutes | Entries lost or doubled | Ledger jobs never give up; ledger key (T6) | M3.3 | prompt | `LedgerJobsTest.T6_ledgerOffForFiveMinutesThenItCatchesUp`, `RealLedgerTest.T6_ledgerFrozenForFiveMinutesThenItCatchesUp` |
| E27 | The refund's ledger job overtakes the capture's | Refused: not enough money | Job dependency | M3.3 | prompt | `LedgerJobsTest.theRefundWaitsUntilTheCaptureIsWritten` |
| E28 | The ledger answers 401 or 403 | Customers refunded because of our typo | Keep the job, log an error, never refund | M3.3 | prompt | `LedgerJobsTest.aProblemThatIsNotARefusalKeepsTheJobAndTheMoney` |
| E29 | The shop's server is off | The shop never hears | Growing gaps, dead after 8, staff retry (T7) | M3.4 | prompt | `WebhookTest.T7_shopServerOffThenDeadThenStaffRetryDeliversIt` |
| E30 | The shop's webhook address redirects to a private address | Our server calls our own network (SSRF) | Only staff set the address; redirects are never followed | M3.4 | research, [OWASP](https://cheatsheetseries.owasp.org/cheatsheets/Webhook_Security_Cheat_Sheet.html) | `WebhookTest.aRedirectIsNotFollowed` |
| E47 | Our setting for the ledger's address is wrong, and some other server answers 404 | It looks like "account does not exist", and every customer is refunded | Only an answer in the ledger's own error format counts as a refusal | M3.3 | our own reasoning | `LedgerJobsTest.aProblemThatIsNotARefusalKeepsTheJobAndTheMoney` |
| E31 | The bank is slow and every request waits | No database connection is left for anyone | No transaction is open during a bank call | M2.3 | research, [Brandur](https://brandur.org/idempotency-keys) | `ChargeOnceTest.aSlowBankDoesNotUseUpTheDatabaseConnections` |

## Money, limits and time

| ID | What happens | What would go wrong | What handles it | Task | Origin | Status |
|---|---|---|---|---|---|---|
| E32 | Amount is 0, negative, 1.5, "500", or larger than a `long` | Wrong or free payments | Strict JSON, validation, database check | M1.3 | research | `PaymentApiTest.aBadAmountIsRefused` |
| E33 | One shop floods the API | Other shops are slowed down | Token bucket per shop (T8) | M5.1 | prompt | `ShopLimitsTest.T8_aShopThatFloodsUsGets429AndOthersAreFine` |
| E34 | The clock goes backwards, or a bucket sits idle for a year | Negative tokens, or a number overflow | Never less than 0 time passed; cap before multiplying | M5.1 | research | `RateLimiterTest.aYearOfSilenceDoesNotOverflow`, `aClockThatIsSetBackNeitherTakesTokensNorBlocksTheShop` |
| E35 | Two jobs are due at the same instant | Random order | The heap breaks ties by job ID | M6.1 | research | `JobSchedulerTest.runsByTimeAndOnTheSameInstantByNumber` |
| E36 | A job is cancelled while it sits in the heap | A cancelled job runs | The table is the truth: claiming it fails | M6.2 | research | `JobGraphTest.aJobThatIsCancelledWhileItWaitsInTheHeapDoesNotRun` |
| E37 | Jobs that wait for each other in a circle | They wait for ever | Topological sort refuses the circle (T9) | M6.3 | prompt | `JobGraphTest.T9_aCircleIsRefusedAndNothingIsStored`, `TopologicalSortTest.aCircleIsRefusedAndNamed` |
| E38 | A cache of size 1, or size 0 | Broken links in the list | Size 1 is tested; size 0 is refused | M4.4 | research | `LruCacheTest.sizeOneWorksAndSizeZeroIsRefused` |
| E39 | A payment at 00:00 in India, which is 18:30 UTC the day before | It lands in the wrong day's file | Days are cut in `Asia/Kolkata` | M6.4 | research | `BankStatementTest.aDayEndsAtMidnightInIndia` |
| E48 | We hand the bank's file to the ledger and die before we write its number down | The next try is refused (409), and the day is never compared | The job goes dead at once and says what to do. Nothing is guessed (D-049) | M6.4 | our own reasoning | `EndOfDayTest.aLostStatementNumberNeedsAPerson` |
| E49 | The day is compared while an entry of that day is still on its way to the ledger | It looks missing, and staff search for money that is not lost | Comparing waits until the day's own work is done | M6.4 | prompt | `EndOfDayTest.entriesThatAreOnlyLateAreWaitedFor` |
| E50 | The approval is answered, and its check job wakes up while the capture is running | It asks about the capture, too early and beside the job of the capture itself | The answer and the end of its check job are saved together | M7.3 | found by looking at the console | `BankTroubleTest.whileWeWaitExactlyOneJobAsksTheBank` |

## Who may do what

| ID | What happens | What would go wrong | What handles it | Task | Origin | Status |
|---|---|---|---|---|---|---|
| E40 | Shop 1 asks for shop 2's payment | It learns the payment exists | Always 404, never 403 | M1.3 | prompt | `PaymentApiTest.shop1CannotTellThatShop2sPaymentExists` |
| E41 | A shop key is used on a staff endpoint | A shop retries jobs or adds merchants | Roles, 403 | M1.1 | prompt | `LoginTest.aShopCannotUseStaffEndpoints` |
| E42 | A real card number is sent as the token | We store card data | Token must match `tok_[a-z_]+` | M1.3 | prompt | `PaymentApiTest.anythingThatIsNotATokenIsRefused` |

## Cancelling, expiry and leaked keys (features added after the research)

| ID | What happens | What would go wrong | What handles it | Task | Origin | Status |
|---|---|---|---|---|---|---|
| E43 | A cancel and a capture arrive together | Money taken for a cancelled order | Both start from AUTHORISED; the guarded `UPDATE` lets one win | M2.5 | research | `CancelTest.aCancelAndACaptureAtOnceNeverBothHappen` |
| E44 | The 7 day limit passes just as the shop captures | The hold is released while we charge | Same guard; the loser does nothing | M3.6 | research, [Stripe](https://docs.stripe.com/payments/place-a-hold-on-a-payment-method) | `ExpiryTest.theLastMomentCaptureAndTheExpiryNeverBothHappen` |
| E45 | A leaked API key is used after it was replaced | Someone else can charge customers | Only the current key's hash is accepted | M3.7 | research | `WebhookTest.aReplacedApiKeyStopsWorkingAtOnce` |
| E46 | A webhook is sent while its secret is being changed | The shop rejects a real message | Signed with the old and new secret during the overlap | M3.7 | research, [Standard Webhooks](https://github.com/standard-webhooks/standard-webhooks/blob/main/spec/standard-webhooks.md) | `WebhookTest.whileASecretIsBeingReplacedBothSecretsSign` |

## Running it

| ID | What happens | What would go wrong | What handles it | Task | Origin | Status |
|---|---|---|---|---|---|---|
| E56 | Payments arrive faster than the ledger writes | Customers wait for the ledger, or entries are lost | Entries are jobs. The backlog waits in the table and is worked off | M8.2 | prompt | `bench/run.ps1 pay` (measured: 8,242 waited, 0 lost) |
| E57 | The ledger is not there when we start | The payment service does not start either | We only need our own database to start | M8.1 | own | Seen with `docker compose`: started without the ledger |
| E58 | `.env` lies in the folder that Docker builds from | The passwords end up inside an image | `.dockerignore` lets in only the source code | M8.1 | own | Looked into the image: no `.env` |

## The staff console

| ID | What happens | What would go wrong | What handles it | Task | Origin | Status |
|---|---|---|---|---|---|---|
| E51 | New payments arrive while a person loads older ones | With page numbers, rows shift: one is shown twice, another never | "Older than this payment" instead of "page 2" | M7.2 | own | `PaymentAdminTest.showsTheNewestFirstAndOlderOnesWithoutGapsOrRepeatsEvenIfNewOnesArrive` |
| E52 | The API stops answering while the console is open | Old data looks like new data | The data stays, with "Could not refresh. Showing 16:03:12." | M7.2 | own | `console.spec: old data stays on the screen and says that it is old` |
| E53 | The clock of a laptop is 5 hours wrong | "Waiting for the bank for 5 h" | The API sends its own time, and the console counts from that | M7.3 | own | `console.spec: a laptop with a wrong clock still shows how long we wait` |
| E54 | Another web page calls the staff API from a staff member's browser | It could read payments | Only the console's address is allowed (CORS), and there is no cookie to misuse | M7.1 | own | `ConsoleContractTest.onlyTheConsoleMayCallFromABrowserAndOnlyTheStaffPart` |
| E55 | The API changes and the console does not | A screen breaks only when somebody opens it | The console's types are made from the API, and a test compares the two | M7.1 | own | `ConsoleContractTest.theConsoleKnowsTheApiAsItIsNow` |
