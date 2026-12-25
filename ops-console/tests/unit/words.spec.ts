import { expect, test } from "@playwright/test";
import type { Cause, Job, State, Step } from "../../src/api/queries";
import { formatPaise } from "../../src/lib/money";
import { clockAfter, duration, moment } from "../../src/lib/time";
import { heightOf, timeline } from "../../src/lib/timeline";
import { jobStatus } from "../../src/lib/words";

const START = Date.parse("2026-12-25T08:33:02Z"); // 14:03:02 in India

/** For example [0, "CREATED"], [1, "AUTHORISING"]: seconds after the start, and the state. */
function history(...steps: [number, State, Cause?][]): Step[] {
  return steps.map(([seconds, state, cause = "API"], i) => ({
    from: steps[i - 1]?.[1] ?? null,
    state,
    cause,
    at: new Date(START + seconds * 1000).toISOString(),
  }));
}

test("money never goes through a float", () => {
  expect(formatPaise(49_900)).toBe("₹499.00");
  expect(formatPaise(15_000_000)).toBe("₹1,50,000.00");
  expect(formatPaise(1)).toBe("₹0.01");
  expect(formatPaise(9_007_199_254_740_993n)).toBe("₹9,00,71,99,25,47,409.93"); // one more than a float can count
});

test("times are shown as in India, and long waits stay readable", () => {
  expect(moment(START)).toBe("25 Dec 14:03");
  expect(clockAfter(START, START - 1000)).toBe("14:03:02");
  expect(clockAfter(START, START - 86_400_000)).toBe("25 Dec 14:03:02");
  expect([0.23, 4.96, 60, 68, 7500, 541_000].map(duration)).toEqual([
    "under 1 s", "5 s", "1 min", "1 min 8 s", "2 h 5 min", "6 d 6 h",
  ]);
});

test("a line grows by the same amount for every doubling, and never without end", () => {
  expect([0, 1, 5, 60].map(heightOf)).toEqual([24, 36, 55, 95]);
  expect(heightOf(7 * 86_400)).toBe(120);
});

test("a quick answer is a solid line without words", () => {
  const [, asked] = timeline(history([0, "CREATED"], [0, "AUTHORISING"], [0.2, "AUTHORISED"]), START);
  expect(asked.gap).toMatchObject({ unknown: false, note: null });
});

test("the not-knowing is dashed, and the words say how it ended", () => {
  const ended = (cause: Cause) => timeline(history([0, "CAPTURING"], [5, "CAPTURED", cause]), START)[0].gap;
  expect(ended("API")?.note).toBe("The bank took 5 s.");
  expect(ended("RECOVERY")?.note).toBe("The bank did not answer. We asked again and had the answer after 5 s.");
  expect(ended("CALLBACK")?.note).toBe("The bank did not answer. It told us 5 s later.");
  expect(ended("RECOVERY")?.unknown).toBe(true);
});

test("while we wait, the open end is dashed from the first moment and counts up", () => {
  const steps = history([0, "CAPTURING"]);
  expect(timeline(steps, START + 300)[0].gap?.unknown).toBe(true);
  expect(timeline(steps, START + 42_000)[0].gap?.note).toBe(
    "Waiting for the bank for 42 s. We will ask again by ourselves.",
  );
  // A clock that is a little behind must not draw a negative wait.
  expect(timeline(steps, START - 5_000)[0].gap?.seconds).toBe(0);
});

test("a finished payment has an end", () => {
  expect(timeline(history([0, "CAPTURING"], [1, "CAPTURED"]), START + 9_999_000).at(-1)?.gap).toBeNull();
});

test("a refused refund does not look like a new payment", () => {
  const last = timeline(history([0, "CAPTURED"], [1, "REFUNDING"], [2, "CAPTURED"]), START).at(-1);
  expect(last).toMatchObject({ words: "The bank refused the refund", tone: "failed" });
});

test("a job says when the next try is, and how many are left if we give up at some point", () => {
  const job = { status: "READY", attempts: 2, maxAttempts: 8, runAt: "2026-12-25T08:36:12Z" } as Job;
  const now = "2026-12-25T08:36:00Z";
  expect(jobStatus(job, now)).toBe("Try 3 of 8 at 14:06:12");
  expect(jobStatus({ ...job, maxAttempts: 0 }, now)).toBe("Try 3 at 14:06:12");
  expect(jobStatus({ ...job, attempts: 0 }, now)).toBe("Starts 14:06:12");
});
