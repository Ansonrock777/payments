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
