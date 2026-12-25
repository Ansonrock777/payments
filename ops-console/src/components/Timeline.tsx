"use client";

import clsx from "clsx";
import { useState } from "react";
import type { Step } from "@/api/queries";
import { clockAfter, duration, useNow } from "@/lib/time";
import { timeline } from "@/lib/timeline";
import { Mark } from "./ui";

/** What happened, with the time that nobody knew anything drawn as a dashed line (DESIGN.md section 9). */
export function Timeline({ history, ahead }: { history: Step[]; ahead: number }) {
  const now = useNow() + ahead;
  const [alreadyThere] = useState(history.length);
  const moments = timeline(history, now);
  return (
    <ol>
      {moments.map((m, i) => (
        <li key={i} className={clsx("grid grid-cols-[10px_1fr] gap-x-4", i >= alreadyThere && "arrives")}>
          <div className="flex flex-col items-center pt-[5px]">
            <Mark tone={m.tone} />
            {m.gap && (
              <span
                aria-hidden
                className={clsx("mt-1 -mb-1 grow", m.gap.unknown ? "unknown" : "w-px bg-field")}
                style={{ minHeight: m.gap.height }}
              />
            )}
          </div>
          <div className={clsx(m.gap && "pb-2")}>
            <div className="flex flex-wrap gap-x-4">
              <time dateTime={m.step.at} className="text-ink-muted tabular-nums">
                {clockAfter(m.step.at, moments[i - 1]?.step.at)}
              </time>
              <span className="font-medium">{m.words}</span>
            </div>
            {m.cause && <p className="text-ink-muted">{m.cause}</p>}
            {m.gap?.unknown && (
              <p className="mt-1 text-waiting">
                <span className="sr-only">Not known for {duration(m.gap.seconds)}. </span>
                {m.gap.note}
              </p>
            )}
            {m.gap && !m.gap.unknown && m.gap.seconds >= 1 && (
              <p className="mt-1 text-xs text-ink-muted tabular-nums">{duration(m.gap.seconds)}</p>
            )}
          </div>
        </li>
      ))}
    </ol>
  );
}
