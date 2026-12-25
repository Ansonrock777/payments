"use client";

import { useState, type FormEvent } from "react";
import { useAuth } from "@/lib/auth";
import { useTitle } from "@/lib/title";
import { Button } from "./ui";

export function SignIn() {
  const { signIn } = useAuth();
  const [error, setError] = useState<string | null>(null);
  const [busy, setBusy] = useState(false);
  useTitle("Sign in");

  async function submit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    const form = new FormData(event.currentTarget);
    setBusy(true);
    setError(null);
    setError(await signIn(String(form.get("username")), String(form.get("password"))));
    setBusy(false);
  }

  const field = "mt-1 h-8 w-full border border-field bg-surface px-3 pointer-coarse:h-11";
  return (
    <main className="px-4 py-12 sm:px-12 sm:py-24">
      {/* post, so that a password can never end up in the address if the script has not loaded */}
      <form method="post" onSubmit={submit} className="max-w-xs">
        <h1 className="text-2xl font-semibold">Payments console</h1>
        <p className="mt-1 text-ink-muted">What happened to a payment, and is anything stuck?</p>

        <label htmlFor="username" className="mt-8 block font-medium">
          User name
        </label>
        <input id="username" name="username" autoComplete="username" autoCapitalize="none" required className={field} />
        <label htmlFor="password" className="mt-4 block font-medium">
          Password
        </label>
        <input
          id="password"
          name="password"
          type="password"
          autoComplete="current-password"
          required
          aria-describedby="keeps"
          className={field}
        />
        <p id="keeps" className="mt-2 text-xs text-ink-muted">
          Kept only while this page is open. A reload signs you out.
        </p>
        <p role="alert" className="mt-4 text-failed empty:hidden">
          {error}
        </p>
        <Button type="submit" primary className="mt-4" disabled={busy}>
          {busy ? "Signing in" : "Sign in"}
        </Button>
      </form>
    </main>
  );
}
