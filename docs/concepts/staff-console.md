# How the console talks to the API

Four small ideas that keep the screen honest.

**Older than this one (cursor paging).** Example: user 1 looks at payments 100 to 51 and asks for more. Meanwhile
payment 101 arrives. "Page 2" would now show payment 51 again. "Older than payment 51" still starts at 50.
It is also fast: the database jumps to the place in the index, O(log n), and does not count the rows before it.
Its limit: you cannot jump straight to page 7.

**CORS.** A browser lets a page call another address only if that address agrees. Example: the console on port 3001
may call the staff part of the API on port 8090. Any other page may not. CORS protects people in a browser. It does
not stop a program, so the login is still checked every time.

**Old data says that it is old.** Example: the API stops at 16:03. The table stays, with "Could not refresh. Showing
16:03:12.". An empty screen would tell staff less.

**The server's clock.** The waiting time is counted from the time that the API sends, not from the laptop's.

- Code: `PaymentAdmin`, `SecurityConfig`, `ops-console/src/api/queries.ts`, `Timeline.tsx`
- Proved by: `PaymentAdminTest`, `ConsoleContractTest`, `ops-console/tests/e2e/console.spec.ts`
