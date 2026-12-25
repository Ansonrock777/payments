import clsx from "clsx";
import type { ButtonHTMLAttributes, ReactNode } from "react";
import type { Tone } from "@/lib/words";

export function Button({
  primary = false,
  className,
  ...props
}: ButtonHTMLAttributes<HTMLButtonElement> & { primary?: boolean }) {
  return (
    <button
      type="button"
      className={clsx(
        "inline-flex h-8 items-center justify-center border px-3 font-medium whitespace-nowrap disabled:opacity-60",
        "motion-safe:transition-transform motion-safe:duration-150 motion-safe:ease-[cubic-bezier(0.23,1,0.32,1)] motion-safe:active:scale-[0.97]",
        "pointer-coarse:h-11",
        primary ? "border-accent bg-accent text-accent-ink" : "border-field bg-surface text-ink hover:border-ink",
        className,
      )}
      {...props}
    />
  );
}

/** For things that go somewhere or do something without being the point of the page. */
export const quiet = "text-ink-muted underline-offset-4 hover:text-ink hover:underline";
export const link = "text-accent underline underline-offset-4 hover:decoration-2 pointer-coarse:py-[13px]";

const COLOURS: Record<Tone, { text: string; soft: string }> = {
  done: { text: "text-done", soft: "bg-done-soft" },
  waiting: { text: "text-waiting", soft: "bg-waiting-soft" },
  failed: { text: "text-failed", soft: "bg-failed-soft" },
  dead: { text: "text-dead", soft: "bg-dead-soft" },
  neutral: { text: "text-ink-muted", soft: "" },
};

/** Every meaning has its own shape, so it also works without colour (DESIGN.md section 5). */
export function Mark({ tone, className }: { tone: Tone; className?: string }) {
  return (
    <svg
      aria-hidden
      viewBox="0 0 10 10"
      width="10"
      height="10"
      fill="none"
      stroke="currentColor"
      strokeWidth="1.6"
      className={clsx("shrink-0", COLOURS[tone].text, className)}
    >
      {tone === "done" && <circle cx="5" cy="5" r="5" fill="currentColor" stroke="none" />}
      {tone === "waiting" && <circle cx="5" cy="5" r="4.1" strokeDasharray="3.1 2.05" />}
      {tone === "failed" && (
        <path
          stroke="none"
          fill="currentColor"
          d="M0 0h10v10H0zM2.9 2 2 2.9 4.1 5 2 7.1l.9.9L5 5.9 7.1 8l.9-.9L5.9 5 8 2.9 7.1 2 5 4.1z"
          fillRule="evenodd"
        />
      )}
      {tone === "dead" && <path d="M5 .9a4.1 4.1 0 1 0 0 8.2 4.1 4.1 0 0 0 0-8.2ZM1.5 5h7" />}
      {tone === "neutral" && <circle cx="5" cy="5" r="4.2" />}
    </svg>
  );
}

export function State({ tone, soft = false, children }: { tone: Tone; soft?: boolean; children: ReactNode }) {
  return (
    <span
      className={clsx(
        "inline-flex items-center gap-2",
        tone === "neutral" ? "text-ink" : COLOURS[tone].text,
        soft && [COLOURS[tone].soft, tone !== "neutral" && "px-2 py-1"],
      )}
    >
      <Mark tone={tone} />
      {children}
    </span>
  );
}

/** The name in the code, beside the words. */
export function Code({ children }: { children: ReactNode }) {
  return <span className="font-mono text-xs text-ink-muted">{children}</span>;
}

/** Nothing could be loaded, not even once. */
export function LoadError({ what, error, onRetry }: { what: string; error: Error; onRetry: () => void }) {
  return (
    <div role="alert" className="border-l-2 border-failed py-1 pl-4">
      <p className="font-medium">{what}</p>
      <p className="mt-1 text-ink-muted">{error.message}</p>
      <Button className="mt-3" onClick={onRetry}>
        Try again
      </Button>
    </div>
  );
}

/** Grey rows in the shape of the table. Only on the first load. */
export function LoadingRows({ columns }: { columns: string[] }) {
  return Array.from({ length: 8 }, (_, row) => (
    <tr key={row} aria-hidden className="border-b border-rule">
      {columns.map((column, i) => (
        <td key={i} className={clsx("h-8 px-3", column)}>
          <span className="loading block h-3 w-3/4" />
        </td>
      ))}
    </tr>
  ));
}
