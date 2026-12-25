import type { Cause, Job, JobType, State } from "@/api/queries";
import { clockAfter } from "./time";

export type Tone = "done" | "waiting" | "failed" | "dead" | "neutral";

/** DESIGN.md section 6. */
export const STATES: Record<State, { words: string; tone: Tone }> = {
  CREATED: { words: "Started", tone: "neutral" },
  AUTHORISING: { words: "Waiting for the bank to approve", tone: "waiting" },
  AUTHORISED: { words: "Approved, not yet taken", tone: "neutral" },
  CAPTURING: { words: "Waiting for the bank to take the money", tone: "waiting" },
  CAPTURED: { words: "Money taken", tone: "done" },
  REFUNDING: { words: "Waiting for the bank to refund", tone: "waiting" },
  REFUNDED: { words: "Refunded", tone: "done" },
  VOIDING: { words: "Waiting for the bank to cancel", tone: "waiting" },
  VOIDED: { words: "Cancelled, never taken", tone: "neutral" },
  FAILED: { words: "Bank said no", tone: "failed" },
};

export const isWaiting = (state: State) => STATES[state].tone === "waiting";

export const CAUSES: Record<Cause, string> = {
  API: "The shop asked",
  CALLBACK: "The bank told us",
  RECOVERY: "We asked the bank again",
  SAGA: "The ledger refused, so we gave it back",
  EXPIRY: "Nobody took it in time",
};

/** The filters of the payments list, in the order of a payment's life. */
export const FILTERS: { name: string; words: string; states: State[]; empty: string }[] = [
  { name: "", words: "All", states: [], empty: "No payments yet." },
  {
    name: "waiting",
    words: "Waiting",
    states: ["AUTHORISING", "CAPTURING", "REFUNDING", "VOIDING"],
    empty: "No payments are waiting.",
  },
  { name: "approved", words: "Approved", states: ["AUTHORISED"], empty: "No payments are only approved." },
  { name: "taken", words: "Taken", states: ["CAPTURED"], empty: "No payments are taken." },
  { name: "refunded", words: "Refunded", states: ["REFUNDED"], empty: "No payments are refunded." },
  { name: "cancelled", words: "Cancelled", states: ["VOIDED"], empty: "No payments are cancelled." },
  { name: "failed", words: "Failed", states: ["FAILED"], empty: "No payments have failed." },
];

export const JOBS: Record<JobType, string> = {
  CHECK_BANK: "Ask the bank again",
  LEDGER_CAPTURE: "Write the payment into the ledger",
  LEDGER_REFUND: "Write the refund into the ledger",
  WEBHOOK: "Tell the shop",
  SAGA_REFUND: "Give the money back",
  EXPIRE_HOLD: "Let go if nobody takes the money",
  FETCH_STATEMENT: "Fetch the bank's file",
  UPLOAD_STATEMENT: "Hand the bank's file to the ledger",
  RECONCILE: "Compare the bank with the ledger",
};

/** What is said about a job that is not dead. {@code now} decides if the day has to be named. */
export function jobStatus(job: Job, now: string): string {
  switch (job.status) {
    case "READY": {
      const at = clockAfter(job.runAt, now);
      if (job.attempts === 0) return `Starts ${at}`;
      return `Try ${job.attempts + 1}${job.maxAttempts ? ` of ${job.maxAttempts}` : ""} at ${at}`;
    }
    case "RUNNING":
      return "Running now";
    case "DONE":
      return `Done ${clockAfter(job.finishedAt ?? now, now)}`;
    case "CANCELLED":
      return "Not needed any more";
    default:
      return "Stopped, needs a person";
  }
}
