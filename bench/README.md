# Load test

Real numbers from one laptop, on 2026-12-25. The raw results are in `results/`.

| | |
|---|---|
| Laptop | HP Victus 15 (15-fb0xxx), AMD Ryzen 5 5600H (6 cores, 12 threads), 16 GB RAM, Windows 11 |
| Setup | Everything in Docker Desktop with 8 GB: payment API, fake bank, ledger, two Postgres 18 |
| Load | k6 2.4.0 on the same laptop, 50 users, 60 s, no pause between requests, 200 shops |

The load, the apps and the databases share the same 6 cores, and the bank is ours and answers at once. So this shows
where the time goes. It is not what a server could do.

## Results

| What | A second | Median | p95 | Wrong answers |
|---|---|---|---|---|
| Whole payments (create, then capture) | **182** | 128 ms, then 124 ms | **256 ms**, then 249 ms | 0 of 10,943 |
| The same capture again, with the same key | **9,472** | 4 ms | **12 ms** | 0 of 568,336 |

After each run the captures were counted at the bank, in our database and in the ledger. They always agreed: 31,553 on
each side after all runs, and no dead jobs.

## The ledger catches up

A payment does not wait for the ledger. Its entry is a job, and the ledger is slower than we are:

| Jobs at the same time | Backlog after the run | Time to catch up | Entries a second |
|---|---|---|---|
| 4 (before) | 8,968 | 168 s | 53 |
| 8 (now) | 8,242 | 95 s | **87** |

- **It was our setting, not the ledger.** With 4 workers the ledger was mostly idle. Its own load test reached 96
  deposits a second, so 8 workers use most of what it has. Payments were not slower with 8.
- **Why the ledger stops there:** each request pays for a slow password check, and each deposit locks one shared row.
- **What it means:** above about 87 payments a second for a long time, the backlog grows. No money is lost, but the
  ledger is late. The fix belongs in the ledger: a cheaper login for services, and more than one shared row.

One run each, and 166 to 182 payments a second between runs. Do not read more into small differences.

## Run it

```powershell
docker compose --profile app up -d --build
bench/run.ps1 pay
bench/run.ps1 repeat
```

This adds thousands of payments to the database of the Compose setup.
