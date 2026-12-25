"use client";

import clsx from "clsx";
import { useTheme } from "next-themes";
import Link from "next/link";
import { usePathname } from "next/navigation";
import type { ReactNode } from "react";
import { useAuth } from "@/lib/auth";
import { useShortcuts } from "@/lib/shortcuts";
import { SignIn } from "./SignIn";
import { quiet } from "./ui";

export function AppShell({ children }: { children: ReactNode }) {
  const { signedIn, signOut } = useAuth();
  const { resolvedTheme, setTheme } = useTheme();
  const shortcuts = useShortcuts();
  const onDeadJobs = usePathname().startsWith("/dead-jobs");

  if (!signedIn) return <SignIn />;

  const tab = (href: string, words: string, current: boolean) => (
    <Link
      href={href}
      aria-current={current ? "page" : undefined}
      className={clsx(
        "-mb-px border-b-2 py-3",
        current ? "border-accent font-medium" : "border-transparent text-ink-muted hover:text-ink",
      )}
    >
      {words}
    </Link>
  );
  const button = clsx(quiet, "min-h-6 pointer-coarse:min-h-11");
  return (
    <>
      <a href="#main" className="sr-only focus:not-sr-only focus:absolute focus:z-20 focus:bg-surface focus:p-3">
        Skip to content
      </a>
      <header className="border-b border-rule">
        <div className="flex max-w-[1120px] flex-wrap items-center gap-x-6 px-4 sm:px-6">
          <nav aria-label="Main" className="flex gap-6">
            {tab("/", "Payments", !onDeadJobs)}
            {tab("/dead-jobs", "Dead jobs", onDeadJobs)}
          </nav>
          <div className="flex gap-4 text-xs max-sm:pb-2 sm:ml-auto">
            <button type="button" className={button} aria-pressed={shortcuts.enabled} onClick={shortcuts.toggle}>
              Key shortcuts {shortcuts.enabled ? "on" : "off"}
            </button>
            <button
              type="button"
              className={button}
              onClick={() => setTheme(resolvedTheme === "dark" ? "light" : "dark")}
            >
              {resolvedTheme === "dark" ? "Light theme" : "Dark theme"}
            </button>
            <button type="button" className={button} onClick={signOut}>
              Sign out
            </button>
          </div>
        </div>
      </header>
      <main id="main" className="max-w-[1120px] px-4 py-6 sm:px-6">
        {children}
      </main>
    </>
  );
}
