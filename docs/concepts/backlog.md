# Backlog

When work arrives faster than it is finished, a line of waiting work builds up. That line is the backlog.

**Example from our load test:** 182 payments arrive a second, and 87 ledger entries are written a second. So the line
grows by about 95 a second. After 60 seconds, 8,242 were waiting (some were already done during the run). At 87 a
second they need 8,242 / 87 = 95 seconds.

- The jobs table holds the line, so a restart loses nothing. The customer never waits for it.
- More workers help only while the other side has time left. From 4 to 8 workers we went from 53 to 87 a second. The
  ledger ends at about 96, so 16 workers would mostly wait in the ledger instead of here.
- A backlog that shrinks is a peak. A backlog that always grows means that something is too small.

- Code: `JobScheduler` (workers), `application.yml` (`payments.jobs.workers`)
- Measured by: `bench/run.ps1`, results in `bench/README.md`
