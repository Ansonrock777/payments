# Explain-back questions

Study list, one section per task. Say your answer out loud first, then open the hidden one.
The goal: explain it in 2 minutes with no notes, and do the change task with AI off.

Each concept has four kinds of question: **Predict**, **Explain**, **Change** and **Break**.

## M0 Setup

1. **Predict:** you forget `@IntegrationTest` and write a plain `@SpringBootTest` that uses the
   database. Does it touch the dev database?
   <details><summary>Answer</summary>No. The test classpath always turns on the "test" profile, and the
   dev database settings are switched off in that profile. The test fails to start instead.</details>
2. **Explain:** why does the app log in as `payments_app` and not as `payments_owner`?
   <details><summary>Answer</summary>The app role cannot delete rows or change tables. If user 1 finds a
   way to run SQL through the app, the history still cannot be wiped.</details>
3. **Explain:** why do the tests read the Postgres version out of `docker-compose.yml`?
   <details><summary>Answer</summary>So tests and the dev database can never run different versions.</details>
4. **Change:** make the ArchUnit rule also forbid `org.slf4j` in algorithm packages.
5. **Break:** add `LEDGER` to a committed migration file with Claude. What stops it, and does the same
   thing stop you in your own editor?
   <details><summary>Answer</summary>The Claude hook blocks Claude. Your editor is not blocked, but Flyway
   checks a checksum of every applied file at start-up and refuses to run.</details>

## M1 Payments and states

1. **Predict:** a payment is `REFUNDING` and the bank refuses. Which state comes next, and why not `FAILED`?
   <details><summary>Answer</summary>`CAPTURED`. The refund failed, but the payment itself did not: the
   shop still has the money and may try again.</details>
2. **Predict:** two requests run the guarded update at the same moment. What does each get back?
   <details><summary>Answer</summary>One gets 1 row, the other 0. The second waits for the row lock, then
   Postgres checks the `WHERE` again and finds the new state.</details>
3. **Explain:** why is an API key hashed, but a webhook secret encrypted?
   <details><summary>Answer</summary>We only check the key, so a hash is enough. We must use the secret to
   sign, so we have to be able to read it back.</details>
4. **Explain:** user 1 asks for user 2's payment. Why 404 and not 403?
   <details><summary>Answer</summary>403 would say "it exists, but it is not yours". That tells user 1 which
   IDs are real.</details>
5. **Explain:** why does `AuditLog` refuse to run without a transaction?
   <details><summary>Answer</summary>So the audit row and the action are saved together or not at all.</details>
6. **Change:** add a state `DISPUTED` that can only follow `CAPTURED`. Which three places must change, and
   which test tells you first?
   <details><summary>Answer</summary>The enum and its table, the `CHECK` in a new migration, and the
   hand-written list in `PaymentStateTest`, which fails first.</details>
7. **Break:** remove `AND state = :from` from `PaymentRepository.move` and run `GuardedUpdateTest`. What do
   you see?
   <details><summary>Answer</summary>"Expected size: 1 but was: 10". All ten threads win.</details>

## M2 Bank and idempotency

1. **Predict:** the shop sends the same capture twice, and the bank is still busy with the first. What does
   the second one get?
   <details><summary>Answer</summary>409 with `Retry-After: 1`. We cannot replay an answer we do not have yet.</details>
2. **Predict:** the bank charges user 1 and then the connection breaks. What does the shop get, and what is
   the state?
   <details><summary>Answer</summary>202 and `CAPTURING`. Recovery asks the bank later and moves it to `CAPTURED`.</details>
3. **Explain:** we already have the shop's key. Why do we also send our own key to the bank?
   <details><summary>Answer</summary>The shop's key stops the shop's repeats. The bank key stops ours: after
   a crash we send the request again, and only the bank knows if the first one arrived.</details>
4. **Explain:** why does recovery build `pay_x:capture` from the payment and not make a random key?
   <details><summary>Answer</summary>After a crash a random key is gone. We can always build the same one again.</details>
5. **Explain:** the bank says 404 for our key. Why is the payment not `FAILED`?
   <details><summary>Answer</summary>404 means the request never arrived. Nobody refused anything, so we send it again.</details>
6. **Explain:** after `ON CONFLICT DO NOTHING` changed 0 rows, why is the row read in a second statement?
   <details><summary>Answer</summary>In READ COMMITTED each statement sees what was committed before it began.
   The insert began before the other request committed, so only a new statement is sure to see the row.</details>
7. **Change:** make the retry hint 2 seconds instead of 1. Which test tells you?
8. **Change:** add a fault `REFUSE_THEN_TIMEOUT` to the bank. Which state should the payment end in?
   <details><summary>Answer</summary>`FAILED` for a capture, but only after recovery asked. Until then `CAPTURING`.</details>
9. **Break:** in `BankClient.unknown`, return `Known(false, ...)`. What happens to user 1?
   <details><summary>Answer</summary>User 1 has paid, but the payment says `FAILED`. T3 fails: "expected 202 but was 200".</details>
10. **Break:** remove the attempt check in `PaymentFinisher`. Which test fails, and what would go wrong?
   <details><summary>Answer</summary>`lateNewsAboutAnOldTryIsIgnored`. The refusal of try 1 would end try 2, while
   the bank is paying the money back.</details>

## M3 Jobs, ledger and webhooks

1. **Predict:** we die after the ledger wrote the entry, but before the job is marked done. What happens?
   <details><summary>Answer</summary>The lease runs out and the job runs again. The ledger knows the key and answers
   200 without writing a second entry.</details>
2. **Predict:** user 1's payment is captured and refunded while the ledger is off. The ledger comes back. In
   which order are the entries written?
   <details><summary>Answer</summary>The deposit, then the withdrawal. The refund's job depends on the capture's job.</details>
3. **Predict:** the ledger answers 401 for an hour. How many customers are refunded?
   <details><summary>Answer</summary>None. 401 is our own mistake. The jobs wait and try again.</details>
4. **Explain:** why is the job saved in the same transaction as `CAPTURED`?
   <details><summary>Answer</summary>If we die between two transactions, the payment is captured and the ledger
   never hears of it.</details>
5. **Explain:** what is the lease token for, if the lease already has an end time?
   <details><summary>Answer</summary>The end time lets somebody else take the job. The token stops the first
   worker from writing its late result over the second one's.</details>
6. **Explain:** why does the time belong inside the signature?
   <details><summary>Answer</summary>Otherwise user 2 could record a real message, put a new time on it and send it again.</details>
7. **Explain:** why is `Backoff` O(log cap) and not O(failures)?
   <details><summary>Answer</summary>The loop doubles and stops at the cap. From 1 to 60 that is 6 steps, no matter
   if there were 7 failures or 7,000.</details>
8. **Change:** give webhooks 10 tries. Which line, and which test must you then change on purpose?
   <details><summary>Answer</summary>`WEBHOOK(8, ...)` in `JobType`, and the count in T7.</details>
9. **Break:** in `JobRepository.finish` remove `AND lease_token = :token`. What goes wrong, in words?
   <details><summary>Answer</summary>A worker that slept through its lease wakes up and marks a finished job as dead.</details>
10. **Break:** in `PaymentJobs.afterFinish` always add the ledger refund. When is that wrong?
   <details><summary>Answer</summary>After a saga. The ledger never got the money in, so taking it out is refused and
   the job is dead for no reason.</details>

## M4 Bank messages, crashes and the cache

1. **Predict:** the bank's message arrives before the answer to our own call. How many history rows say `CAPTURED`?
   <details><summary>Answer</summary>One, with the cause `CALLBACK`. The answer to our call comes second and changes nothing.</details>
2. **Predict:** the refund is on its way, and an old "capture approved" arrives. What is the state after it?
   <details><summary>Answer</summary>Still `REFUNDING`. The message is about `pay_x:capture`, and we wait for `pay_x:refund:1`.</details>
3. **Predict:** a cache with room for 2. Put A, put B, get A, put C. What is left?
   <details><summary>Answer</summary>A and C. Reading A made B the oldest.</details>
4. **Explain:** why is the signature checked before the JSON is read?
   <details><summary>Answer</summary>Until then the text could be from anybody. Also, the signature is about the exact
   bytes, and reading and writing JSON again can change them.</details>
5. **Explain:** why does the crash test kill a real process instead of throwing an exception?
   <details><summary>Answer</summary>After an exception, clean-up code still runs. After a power cut nothing does.</details>
6. **Explain:** why is an answer put in the cache only after the commit?
   <details><summary>Answer</summary>If the commit fails, the shop would get an answer about something that never happened.</details>
7. **Change:** add a crash point after the refund's first commit. Which line do you add to `CrashIT`?
   <details><summary>Answer</summary>`"before-bank:REFUND"`, and the test must then also call refund.</details>
8. **Break:** in `Signature.isGenuine` remove the time check. Is a stolen message now dangerous?
   <details><summary>Answer</summary>It can be sent again years later. Here the guards still make it harmless, but we
   should not need the last lock on the door.</details>
9. **Break:** in `BankClient` treat a timeout as a refusal and run `LongRunIT`. What do you see?
   <details><summary>Answer</summary>Payments that are `FAILED` although the bank has charged.</details>

## M5 Rate limiter

1. **Predict:** a bucket holds 3 and gets 2 a second. 10 requests come at once. How many get through, and what is the wait?
   <details><summary>Answer</summary>3 get through. The next token is there in half a second.</details>
2. **Predict:** shop 1 floods the API. What does shop 2 notice?
   <details><summary>Answer</summary>Nothing from the limiter, because it has its own bucket.</details>
3. **Predict:** a shop gets a 429 for a capture and sends it again with the same key. What happens?
   <details><summary>Answer</summary>It works. The 429 came before the key was saved.</details>
4. **Explain:** why is there no background job that fills the buckets?
   <details><summary>Answer</summary>We work out what was added when the next request comes. 1,000 quiet shops cost nothing.</details>
5. **Explain:** why does `TokenBucket` compare before it multiplies?
   <details><summary>Answer</summary>A year in nanoseconds times 1,000 does not fit in a `long`. It becomes a wrong
   number, and the shop is blocked for no reason.</details>
6. **Explain:** the window is O(1) "on average". What is the worst single call?
   <details><summary>Answer</summary>O(limit), when all old times fall out together. But each time falls out only once.</details>
7. **Change:** allow 20 at once and 10 a second. Which file?
   <details><summary>Answer</summary>`application.yml`, `payments.rate-limit`. No code.</details>
8. **Break:** remove `synchronized` from `tryTake`. Which test fails, and with which number?
   <details><summary>Answer</summary>`manyThreadsGetExactlyTheBurst`. We saw 1,334 instead of 1,000.</details>

## M6 Scheduler and end of day

1. **Predict:** a heap holds 1, 3, 2, 7, 4. You add 0. Where does it end up, and after how many swaps?
   <details><summary>Answer</summary>At the top, after 2 swaps: with 2, then with 1.</details>
2. **Predict:** the scheduler sleeps for 10 minutes. User 1 pays now. When does the ledger's job run?
   <details><summary>Answer</summary>At once. The new job wakes the scheduler up after the commit.</details>
3. **Predict:** A waits for B, B waits for A, and C waits for nobody. You save all three. What is in the table?
   <details><summary>Answer</summary>Nothing. The whole group is refused, C too.</details>
4. **Explain:** a job is cancelled while the heap still has it. Why is that not a problem?
   <details><summary>Answer</summary>The heap only rings the bell. Claiming asks the table, and the table says no.</details>
5. **Explain:** why does the last item go to the top when the smallest is taken out?
   <details><summary>Answer</summary>The list must not get a hole. Taking the last one keeps it full, and then only one
   path has to be repaired.</details>
6. **Explain:** why does a payment at 00:00 in India belong to a different day in UTC?
   <details><summary>Answer</summary>India is 5 and a half hours ahead. Midnight there is 18:30 the day before in UTC.</details>
7. **Change:** run at most 16 jobs at a time. Which setting, and what else gets busier?
   <details><summary>Answer</summary>`payments.jobs.workers`. The ledger and the database connections (10 in total).</details>
8. **Break:** in `JobScheduler.load` clear the heap after reading the table instead of before. What can go wrong?
   <details><summary>Answer</summary>A job that is saved while we read is told to the heap and then thrown away. It
   waits until the next read, up to 10 seconds.</details>
9. **Break:** let `RECONCILE` ignore open ledger jobs. What will staff see in the morning?
   <details><summary>Answer</summary>Breaks for payments that are fine and only came late.</details>

## M7 Staff console

1. **Predict:** you see payments 100 to 51. Payment 101 arrives, then you click "Load older". What is the first new row?
   <details><summary>Answer</summary>Payment 50. We ask for "older than 51", so 101 changes nothing.</details>
2. **Predict:** the API stops while you look at the list. What do you see after a few seconds?
   <details><summary>Answer</summary>The same rows, and "Could not refresh. Showing 16:03:12." in red.</details>
3. **Explain:** why is part of the line in the timeline dashed?
   <details><summary>Answer</summary>In that time nobody knew if the money was taken. A timeout is not a failure.</details>
4. **Explain:** does CORS stop a thief with a stolen password who uses a script?
   <details><summary>Answer</summary>No. Only browsers follow CORS. The password must be changed.</details>
5. **Explain:** why does "Retry" not ask "Are you sure?"
   <details><summary>Answer</summary>Every job can run twice without harm, so there is nothing to be afraid of.</details>
6. **Change:** show 100 payments at once. What has to change?
   <details><summary>Answer</summary>`PAGE` in `PaymentAdmin`. The console only asks if there are more.</details>
7. **Break:** rename `amountPaise` in `PaymentAdmin`. Which check fails first?
   <details><summary>Answer</summary>`ConsoleContractTest`. After making the types again, the type check names each screen.</details>
8. **Break:** in `PaymentDetail` pass 0 instead of the difference between the clocks. Who sees a wrong time?
   <details><summary>Answer</summary>Only a person whose laptop has a wrong clock. That is why it is hard to notice.</details>

## M8 Containers and load

1. **Predict:** 100 payments arrive a second for 60 seconds, and the ledger writes 80 a second. How long until it has
   caught up after that?
   <details><summary>Answer</summary>20 too many a second, times 60, is 1,200. 1,200 / 80 = 15 seconds.</details>
2. **Predict:** you double the workers from 8 to 16. Is the ledger twice as fast?
   <details><summary>Answer</summary>No. It ends at about 96 a second. The jobs then wait inside the ledger.</details>
3. **Explain:** why is a repeated capture about 50 times faster than a new payment?
   <details><summary>Answer</summary>The final answer is in memory (LRU cache). No bank call and no database write.</details>
4. **Explain:** why does the API reach its database at `postgres` and not at `localhost` inside Compose?
   <details><summary>Answer</summary>Every container has its own localhost. The others are reached by their names.</details>
5. **Explain:** what is the use of two stages in the Dockerfile?
   <details><summary>Answer</summary>Maven and the JDK stay behind. The final image is smaller and gives an attacker
   fewer tools.</details>
6. **Change:** the ledger is in another folder. What do you set?
   <details><summary>Answer</summary>`LEDGER_PATH`, for example in `.env`.</details>
7. **Break:** remove the `.dockerignore`. What is the danger?
   <details><summary>Answer</summary>`.env` is sent to the build. One wrong `COPY . .` later, the passwords are in the
   image.</details>

## M9 The whole system

1. **Predict:** in demo step 2 you leave the bank's own messages on. What does the shop get after 5 seconds?
   <details><summary>Answer</summary>200 CAPTURED. The bank's message finished the payment while the request was still
   waiting, and the request reads the saved answer. We saw exactly that in the first run.</details>
2. **Predict:** the app is killed before the bank was asked, not after. What does recovery hear from the bank?
   <details><summary>Answer</summary>"Never seen". It then sends the capture with the same key.</details>
3. **Explain:** in one minute, to somebody who does not program: why is charging exactly once hard?
   <details><summary>Answer</summary>You send a letter "take the money" and hear nothing. Did the letter get lost, or the
   answer? If you write again, you may pay twice. So each letter has a number, and the bank does the same number only
   once.</details>
4. **Explain:** who promises "exactly once", we or the bank?
   <details><summary>Answer</summary>Both. We may ask many times. The bank must know that it is the same question.</details>
5. **Change:** run two copies of the payment service. What works, and what does not?
   <details><summary>Answer</summary>Jobs and payments work, because the database decides. The rate limit counts in the
   memory of each copy, so a shop could send twice as much.</details>
6. **Break:** change `finish` so that it adds jobs even when its `UPDATE` changed no row. What goes wrong?
   <details><summary>Answer</summary>The bank's message and the request both add jobs. The job table refuses the second
   one by its unique name, so there are two safety nets. Without that name, the shop would hear it twice.</details>
