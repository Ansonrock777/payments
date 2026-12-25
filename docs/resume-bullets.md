# Resume bullets

Every number was measured in this repository (source in brackets). Leave out any number that you cannot show again.

- Built a payment service (Java 25, Spring Boot 4, Postgres 18) that charges exactly once under retries, bank timeouts and
  crashes, using idempotency keys, guarded state changes and a transactional outbox; verified with 204 automated tests plus 5
  against the real ledger. [`mvnw verify`, `-Pe2e`]
- Proved crash safety by killing the real application process at 9 points of a payment: after every restart each payment
  finished correctly with one charge. [`CrashIT`, T4]
- Load-tested 55,286 payments at 155 to 182 a second (p95 250 to 320 ms per request) on one laptop with k6: 0 wrong answers,
  and bank, payments and ledger agreed after every run. [bench/README.md]
- Found through measurement that the job settings held back the downstream ledger, and raised its rate from 53 to between 82
  and 88 entries a second. [bench/README.md, D-060]
- Wrote the scheduler (binary heap), dependency sort, LRU cache and rate limiters by hand, compared token bucket and sliding
  window with JMH and documented the choice. [ADR-0005]
- Built a staff console (Next.js 16) that shows for each payment when the outcome was unknown and how it was resolved;
  keyboard-friendly, with no axe findings in light and dark mode. [`npx playwright test`, 21 tests]

**Be ready to explain:** why the bank is called between two transactions, what happens when the app dies after the bank took
the money, and why the bank has to help. Practise with [EXPLAIN-BACK.md](EXPLAIN-BACK.md).
