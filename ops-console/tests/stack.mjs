// A throwaway copy of everything behind the console, filled with payments that really went wrong:
//   npm run stack        (first: .\mvnw.cmd package -DskipTests)
// Database 5436, API 8090, bank 8091, a pretend shop and ledger 8092. It never reads .env, and every
// password here belongs only to this database, which is thrown away.
import { execFileSync, spawn } from "node:child_process";
import { copyFileSync, mkdirSync, mkdtempSync, readFileSync, readdirSync } from "node:fs";
import { createServer } from "node:http";
import { tmpdir } from "node:os";
import path from "node:path";
import { setTimeout as sleep } from "node:timers/promises";

const ROOT = path.resolve(import.meta.dirname, "../..");
const DB = "payments-console-db";
const API = "http://localhost:8090";
const BANK = "http://localhost:8091";
const STAFF = `Basic ${Buffer.from("staff:console-staff-pw").toString("base64")}`;
const SECRET = "only-for-tests-and-not-a-real-secret";

const docker = (...args) => execFileSync("docker", args, { stdio: ["ignore", "ignore", "pipe"] });

// --- the pretend shop and ledger ---------------------------------------------------------------
// The ledger says no to account 13 for good, and once "this key was used for something else" to every
// amount that ends in 09 paise. The second one is a dead job, and a retry then works.
const refusedOnce = new Set();
createServer((request, response) => {
  let body = "";
  request.on("data", (chunk) => (body += chunk));
  request.on("end", () => {
    const key = request.headers["idempotency-key"];
    const reply = (status, json) => {
      response.writeHead(status, { "Content-Type": status < 400 ? "application/json" : "application/problem+json" });
      response.end(JSON.stringify(json));
    };
    if (request.url === "/hooks") return reply(200, {});
    if (request.url.includes("/13/") || /"accountId":\s*13\b/.test(body)) {
      return reply(422, { detail: "This account is closed." });
    }
    if (/09[,}\s]/.test(body.match(/"amountPaise":\s*\d+[,}\s]/)?.[0] ?? "") && !refusedOnce.has(key)) {
      refusedOnce.add(key);
      return reply(409, { detail: "This key was used for a different entry." });
    }
    reply(201, { id: 1 });
  });
}).listen(8092);

// --- database, bank, API -------------------------------------------------------------------------
const image = readFileSync(path.join(ROOT, "docker-compose.yml"), "utf8").match(/image:\s*(postgres:\S+)/)[1];
try {
  docker("rm", "-f", DB); // left over from last time
} catch {
  // there was none
}
docker(
  "run", "-d", "--rm", "--name", DB, "-p", "5436:5432",
  "-e", "POSTGRES_USER=payments_owner", "-e", "POSTGRES_PASSWORD=console-owner-pw",
  "-e", "POSTGRES_DB=payments", "-e", "PAYMENTS_APP_PASSWORD=console-app-pw",
  "-v", `${path.join(ROOT, "db/init")}:/docker-entrypoint-initdb.d:ro`, image,
);
for (let i = 0; ; i++) {
  try {
    docker("exec", DB, "pg_isready", "-h", "127.0.0.1", "-U", "payments_owner");
    break;
  } catch (e) {
    if (i === 60) throw e;
    await sleep(1000);
  }
}

// Copies, because Windows locks a running jar. An empty folder, so that no .env is found.
const work = mkdtempSync(path.join(tmpdir(), "payments-console-"));
const socketFolder = path.join(ROOT, "payment-api/target");
mkdirSync(socketFolder, { recursive: true });
const apps = [];
function start(name, ...options) {
  const target = path.join(ROOT, name, "target");
  const jar = readdirSync(target).find((f) => f.startsWith(name) && f.endsWith(".jar"));
  if (!jar) throw new Error(`No ${name} jar. First: .\\mvnw.cmd package -DskipTests`);
  const copy = path.join(work, `${name}.jar`);
  copyFileSync(path.join(target, jar), copy);
  const app = spawn("java", [`-Djdk.net.unixdomain.tmpdir=${socketFolder}`, "-jar", copy, ...options], {
    cwd: work,
    stdio: ["ignore", "ignore", "inherit"],
  });
  app.on("exit", (code) => {
    if (code) console.error(`${name} stopped with ${code}`);
  });
  apps.push(app);
}
function stop() {
  apps.forEach((app) => app.kill());
  try {
    docker("rm", "-f", DB);
  } catch {
    // already gone
  }
  process.exit();
}
process.on("SIGINT", stop);
process.on("SIGTERM", stop);

start("fake-bank", "--bank.hang=20s");
start(
  "payment-api",
  "--spring.datasource.url=jdbc:postgresql://localhost:5436/payments",
  "--spring.datasource.password=console-app-pw",
  "--spring.flyway.user=payments_owner",
  "--spring.flyway.password=console-owner-pw",
  "--payments.staff.password=console-staff-pw",
  `--payments.secrets-key=${"A".repeat(43)}=`,
  `--payments.bank.callback-secret=${SECRET}`,
  "--payments.ledger.url=http://localhost:8092",
  "--payments.ledger.password=x",
  "--payments.http.read-timeout=2s",
  "--payments.recovery.check-after=5s",
  "--payments.end-of-day.cron=-",
);
for (const url of [BANK, API]) {
  for (let i = 0; ; i++) {
    const up = await fetch(`${url}/actuator/health`).then((r) => r.ok, () => false);
    if (up) break;
    if (i === 90) throw new Error(`${url} did not start`);
    await sleep(1000);
  }
}

// --- what happened today -------------------------------------------------------------------------
async function post(url, headers, body) {
  const response = await fetch(url, {
    method: "POST",
    headers: { "Content-Type": "application/json", ...headers },
    body: body && JSON.stringify(body),
  });
  if (!response.ok) throw new Error(`${url}: ${response.status} ${await response.text()}`);
  return response.status === 204 ? null : response.json();
}
const newShop = (name, ledgerAccountId, webhookUrl = "http://localhost:8092/hooks") =>
  post(`${API}/admin/merchants`, { Authorization: STAFF }, { name, webhookUrl, ledgerAccountId });
const call = (shop, url, body) =>
  post(API + url, { Authorization: `Bearer ${shop.apiKey}`, "Idempotency-Key": crypto.randomUUID() }, body);
const pay = (shop, reference, amountPaise, customerToken = "tok_ok") =>
  call(shop, "/payments", { amountPaise, customerToken, reference });
const act = (shop, payment, action) => call(shop, `/payments/${payment.id}/${action}`);
const breakBank = (payment, operation, fault) => post(`${BANK}/test/faults/${payment.id}:${operation}/${fault}`, {});

const shop1 = await newShop("Shop 1", 7);
const shop2 = await newShop("Shop 2", 8, "http://localhost:1/hooks"); // its server is off
const shop3 = await newShop("Shop 3", 13); // its ledger account is closed

const normal = await pay(shop1, "order-101", 49_900);
await act(shop1, normal, "capture");
await pay(shop1, "order-102", 1_25_000, "tok_declined");
const refunded = await pay(shop1, "order-103", 89_950);
await act(shop1, refunded, "capture");
await act(shop1, refunded, "refund");
const cancelled = await pay(shop2, "A-2290", 15_000_000);
await act(shop2, cancelled, "cancel");
const slow = await pay(shop1, "order-104", 2_49_900);
await breakBank(slow, "capture", "DO_THEN_TIMEOUT");
await act(shop1, slow, "capture");
const undone = await pay(shop3, "B-77", 32_000);
await act(shop3, undone, "capture");
const dead = await pay(shop1, "order-105", 75_009);
await act(shop1, dead, "capture");
await act(shop2, await pay(shop2, "A-2291", 1_25_000), "capture");
await pay(shop2, "A-2292", 64_900);
await sleep(12_000); // until order-104 is found out
const waiting = await pay(shop1, "order-106", 49_900);
for (let i = 0; i < 40; i++) await breakBank(waiting, "capture", "TIMEOUT");
await act(shop1, waiting, "capture");

// Playwright waits for this address.
createServer((request, response) => response.end("ready")).listen(8093);
console.log("Ready. API on 8090. Sign in as staff / console-staff-pw. Ctrl+C stops everything.");
