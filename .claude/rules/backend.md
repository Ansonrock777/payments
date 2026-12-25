---
paths:
  - "payment-api/**"
---
# Backend rules
- SQL through JdbcClient, parameterised only. No JPA.
- Every outgoing HTTP call has a connect and a read timeout.
- Heap, topological sort, LRU cache, rate limiters, backoff and the state table are plain Java:
  no Spring imports (ArchUnit enforces it).
- Clocks are passed in, never read inside an algorithm. Tests never sleep to wait for time.
- Tests use Testcontainers only, never the Compose database.
- Spring Boot 4, Spring Security 7, Jackson 3 and Testcontainers 2 changed APIs: check the docs.
