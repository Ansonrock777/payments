import { useEffect } from "react";
import { cameFrom } from "./back";
import { useShortcuts } from "./shortcuts";

/** Typing in a field must never trigger a shortcut, and Ctrl+K belongs to the browser. */
function isForUs(event: KeyboardEvent): boolean {
  const target = event.target;
  const typing =
    target instanceof HTMLElement &&
    (target.isContentEditable || /^(INPUT|TEXTAREA|SELECT)$/.test(target.tagName));
  return !typing && !event.metaKey && !event.ctrlKey && !event.altKey;
}

function useKey(onKey: (event: KeyboardEvent) => void) {
  const { enabled } = useShortcuts();
  useEffect(() => {
    const listener = (event: KeyboardEvent) => {
      if (isForUs(event) && (enabled || event.key === "Escape")) onKey(event);
    };
    window.addEventListener("keydown", listener);
    return () => window.removeEventListener("keydown", listener);
  }, [onKey, enabled]);
}

/** Next keeps the page before this one, hidden, in the document. Today it comes last, but nobody promises that. */
function visibleRows(): HTMLElement[] {
  return [...document.querySelectorAll<HTMLElement>("[data-row]")].filter((row) => row.checkVisibility());
}

/** j and k move the focus through everything marked with data-row. Enter then works by itself. */
function moveFocus(event: KeyboardEvent) {
  if (event.key !== "j" && event.key !== "k") return;
  const rows = visibleRows();
  const current = rows.indexOf(document.activeElement as HTMLElement);
  const next = current === -1 ? 0 : current + (event.key === "j" ? 1 : -1);
  rows[Math.max(0, Math.min(rows.length - 1, next))]?.focus();
}

/** @param ready the rows are there. Then the focus goes to the payment that a person comes back from. */
export function useRowKeys(ready: boolean) {
  useKey(moveFocus);
  useEffect(() => {
    if (!ready || !cameFrom.opened) return;
    visibleRows()
      .find((row) => row.getAttribute("href") === cameFrom.opened)
      ?.focus();
    cameFrom.opened = "";
  }, [ready]);
}

export function useEscape(goBack: () => void) {
  useKey((event) => {
    if (event.key === "Escape") goBack();
  });
}
