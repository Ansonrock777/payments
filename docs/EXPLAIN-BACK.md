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
