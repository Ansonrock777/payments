// Load test (M8.2). 50 users for 60 s, no pause between requests. SCENARIO is one of:
//   pay:    a new payment and its capture. Two calls to us, two to the bank, one job for the ledger
//   repeat: a capture that is already done, again with the same key (answered from memory)
// Runs inside the Compose network. bench/run.ps1 starts it and then watches the ledger catch up.
import http from "k6/http";
import encoding from "k6/encoding";
import exec from "k6/execution";
import { check } from "k6";

const SCENARIO = __ENV.SCENARIO || "pay";
// One shop may send 50 requests a second. Many shops, so that we measure the service and not its limit.
const SHOPS = 200;
const SECONDS = 60;
const JSON_TYPE = { "Content-Type": "application/json" };

export const options = {
  vus: 50,
  duration: `${SECONDS}s`,
  setupTimeout: "3m",
  summaryTrendStats: ["med", "p(95)", "p(99)", "max"],
  // Never fail. They make k6 report the two requests apart from each other and from the preparation.
  thresholds: { "http_req_duration{name:create}": ["max>=0"], "http_req_duration{name:capture}": ["max>=0"] },
};

const basic = (user, password) =>
  Object.assign({ Authorization: "Basic " + encoding.b64encode(`${user}:${password}`) }, JSON_TYPE);

function expect(res, status, what) {
  if (res.status !== status) throw new Error(`${what}: ${res.status} ${res.body}`);
  return res;
}

export function setup() {
  const staff = basic(__ENV.STAFF_USERNAME, __ENV.STAFF_PASSWORD);
  const owner = basic("asha", __ENV.LEDGER_USER_PASSWORD);
  const shops = [];
  for (let i = 0; i < SHOPS; i++) {
    const ledgerAccountId = expect(http.post("http://ledger:8080/accounts", "{}", { headers: owner }), 201, "account").json("id");
    const shop = expect(
      http.post("http://api:8090/admin/merchants", JSON.stringify({ name: `Bench ${i}`, ledgerAccountId }), { headers: staff }),
      201,
      "shop",
    );
    const headers = Object.assign({ Authorization: `Bearer ${shop.json("apiKey")}` }, JSON_TYPE);
    shops.push(SCENARIO === "repeat" ? { headers, done: pay(headers, `first-${i}`) } : { headers });
  }
  return shops;
}

function capture(id, headers, key) {
  return http.post(`http://api:8090/payments/${id}/capture`, null, {
    headers: Object.assign({ "Idempotency-Key": key }, headers),
    tags: { name: "capture" },
  });
}

function pay(headers, key) {
  const body = JSON.stringify({ amountPaise: 49900, customerToken: "tok_ok", reference: key });
  const made = http.post("http://api:8090/payments", body, {
    headers: Object.assign({ "Idempotency-Key": key }, headers),
    tags: { name: "create" },
  });
  check(made, { "payment authorised": (r) => r.status === 201 && r.json("state") === "AUTHORISED" });
  const id = made.json("id");
  check(capture(id, headers, `${key}-capture`), { "money taken": (r) => r.status === 200 && r.json("state") === "CAPTURED" });
  return { id, key: `${key}-capture` };
}

export default function (shops) {
  const { headers, done } = shops[(exec.vu.idInTest * 4 + (exec.vu.iterationInScenario % 4)) % SHOPS];
  if (SCENARIO === "repeat") {
    check(capture(done.id, headers, done.key), {
      "the first answer again": (r) => r.status === 200 && r.headers["Idempotent-Replayed"] === "true",
    });
  } else {
    pay(headers, `${exec.vu.idInTest}-${exec.vu.iterationInScenario}`);
  }
}

export function handleSummary(data) {
  const { iterations, checks } = data.metrics;
  const ms = (name) => {
    const t = data.metrics[`http_req_duration{name:${name}}`]?.values;
    return t && t.max > 0 ? `\n  ${name}: median ${t.med.toFixed(1)} ms, p95 ${t["p(95)"].toFixed(1)} ms, p99 ${t["p(99)"].toFixed(1)} ms` : "";
  };
  return {
    // Only the measurements: `data` also holds the API keys that setup() made.
    [`/bench/results/${SCENARIO}.json`]: JSON.stringify(data.metrics, null, 2),
    stdout:
      `\n${SCENARIO}: ${(iterations.values.count / SECONDS).toFixed(1)} a second (${iterations.values.count} in total), ` +
      `wrong answers: ${checks.values.fails}${SCENARIO === "pay" ? ms("create") : ""}${ms("capture")}\n`,
  };
}
