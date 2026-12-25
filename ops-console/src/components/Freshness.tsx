"use client";

import { clock, duration, useNow } from "@/lib/time";

/** Old data is never shown as new: it always says how old it is. */
export function Freshness({ updatedAt, failed }: { updatedAt: number; failed: boolean }) {
  const now = useNow();
  if (updatedAt === 0) return null;
  if (failed) {
    return (
      <p role="alert" className="text-failed">
        Could not refresh. Showing {clock(updatedAt)}.
      </p>
    );
  }
  const seconds = Math.max(0, Math.floor((now - updatedAt) / 1000));
  return <p className="text-ink-muted">Updated {seconds < 1 ? "now" : `${duration(seconds)} ago`}</p>;
}
