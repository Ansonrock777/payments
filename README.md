# Payments

A small payment service that charges a customer exactly once, even when requests repeat, the bank
times out or the app crashes. A learning project. No real money, cards or banks.

**Status: nearly done.** Follow it in [PROGRESS.md](PROGRESS.md).

## Run it

You need Docker Desktop, and the [ledger](https://github.com/Ansonrock777/ledger) next to this folder.

```powershell
git clone https://github.com/Ansonrock777/ledger.git
git clone https://github.com/Ansonrock777/payments.git
cd payments
powershell -ExecutionPolicy Bypass -File scripts/new-env.ps1   # makes .env with random passwords
docker compose --profile app up -d --build                     # about 5 minutes the first time
```

The API is at `http://localhost:8090`, with its description at
[/swagger-ui/index.html](http://localhost:8090/swagger-ui/index.html).

## More

- [What is being built](docs/BUILD-PROMPT.md)
- [Edge cases, and what handles each one](docs/EDGE-CASES.md)
- [Decisions and why](docs/DECISIONS.md)
- [Research before the build](docs/RESEARCH.md)
