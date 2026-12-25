import type { Step } from "@/api/queries";
import { duration } from "./time";
import { CAUSES, STATES, isWaiting, type Tone } from "./words";

export type Moment = {
  step: Step;
  words: string;
  tone: Tone;
  cause: string | null;
  /** The line down to the next moment. Null after the last one, unless we are still waiting. */
  gap: { seconds: number; height: number; unknown: boolean; note: string | null } | null;
};

/** Every doubling of the time adds 12 px: 1 s is 36 px, 5 s is 55 px, 60 s is 95 px, and never more than 120. */
export function heightOf(seconds: number): number {
  return Math.min(120, Math.round(24 + 12 * Math.log2(1 + Math.max(0, seconds))));
}

/** Turns the stored history into what DESIGN.md section 9 draws. {@code now} is the server's clock, in ms. */
export function timeline(history: Step[], now: number): Moment[] {
  return history.map((step, i) => {
    const next = history[i + 1];
    const waiting = isWaiting(step.state);
    let gap: Moment["gap"] = null;
    if (next || waiting) {
      const seconds = Math.max(0, ((next ? Date.parse(next.at) : now) - Date.parse(step.at)) / 1000);
      // An answer within a second is the normal case. Nobody has to know about it.
      const unknown = waiting && (!next || seconds >= 1);
      gap = { seconds, height: heightOf(seconds), unknown, note: unknown ? noteFor(next, seconds) : null };
    }
    return { step, ...describe(step), cause: causeOf(step), gap };
  });
}

function noteFor(next: Step | undefined, seconds: number): string {
  const time = duration(seconds);
  if (!next) return `Waiting for the bank for ${time}. We will ask again by ourselves.`;
  if (next.cause === "RECOVERY") return `The bank did not answer. We asked again and had the answer after ${time}.`;
  if (next.cause === "CALLBACK") return `The bank did not answer. It told us ${time} later.`;
  return `The bank took ${time}.`;
}

function describe(step: Step): { words: string; tone: Tone } {
  if (step.from === "REFUNDING" && step.state === "CAPTURED") {
    return { words: "The bank refused the refund", tone: "failed" };
  }
  if (step.from === "VOIDING" && step.state === "AUTHORISED") {
    return { words: "The bank refused to cancel", tone: "failed" };
  }
  return STATES[step.state];
}

function causeOf(step: Step): string | null {
  const started = step.state === "CREATED" || (isWaiting(step.state) && step.state !== "AUTHORISING");
  return started ? CAUSES[step.cause] : null;
}
