# Staff console

What happened to a payment, and is anything stuck? The look and the words are in [docs/DESIGN.md](../docs/DESIGN.md).

## Try it with real failures

Needs Docker Desktop, Java 25 and Node 22. Build the two apps once from the repo root with
`.\mvnw.cmd package -DskipTests`, then here:

```powershell
npm install
npm run stack    # throwaway database, bank and API, with one payment for each kind of trouble
npm run dev      # in a second terminal, then open http://localhost:3001
```

Sign in as `staff` with `console-staff-pw`. This password exists only in the throwaway stack.

## Checks

`npm run lint`, `npm run typecheck`, `npm run build`, and `npx playwright test` (it starts the stack itself).

## When the API changes

1. From the repo root: `.\mvnw.cmd test -pl payment-api "-Dtest=ConsoleContractTest" "-Dopenapi.write=true"`
2. Here: `npm run gen:api`, then `npm run typecheck` shows every screen that has to change.
