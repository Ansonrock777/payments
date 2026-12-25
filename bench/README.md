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

| What | A second | p95 | Wrong answers |
|---|---|---|---|
| Whole payments (create, then capture), once warm | **155 to 182** | 250 to 320 ms each | 0 in 6 runs, 55,286 payments |
| The same capture again, with the same key | **7,400 to 9,900** | 11 to 16 ms | 0 in 3 runs, 1,607,037 repeats |

After every run the captures were counted at the bank, in our database and in the ledger. The three numbers were
always the same, and there were no dead jobs.

All payment runs, in order:

| Run | Jobs at the same time | Payments a second | Backlog after the run | Time to catch up | Ledger entries a second |
|---|---|---|---|---|---|
| 1 | 4 | 170 | 8,968 | 168 s | 53 |
| 2 | 8 | 166 | 7,430 | 84 s | 88 |
| 3 (`results/pay.json`) | 8 | 182 | 8,242 | 95 s | 87 |
| 4, right after a new start | 8 | 90 | 3,859 | 65 s | 59 |
| 5 | 8 | 155 | 6,938 | 85 s | 82 |
| 6 | 8 | 157 | 6,928 | 85 s | 82 |

## What the numbers say

- **The laptop is full.** During runs 5 and 6 its processor was 97 to 99 % busy. The ledger alone used 3 cores, mostly
  for its slow password check on every request. So our own limit is higher than this, and was not measured.
- **Right after a start it is half as fast** (run 4). Java first has to translate the busy parts to fast code.
- **The ledger is slower than we are**, so entries wait in the jobs table. A payment never waits for them.
- **4 workers were our mistake, not the ledger's limit.** With 8 it writes 82 to 88 entries a second instead of 53.
  Its own load test reached 96.
- **What it means:** above about 85 payments a second for a long time, the backlog grows. No money is lost, but the
  ledger is late. The fix belongs in the ledger: a cheaper login for services, and more than one shared row.

## Run it

```powershell
docker compose --profile app up -d --build
bench/run.ps1 pay
bench/run.ps1 repeat
```

This adds thousands of payments to the database of the Compose setup.
