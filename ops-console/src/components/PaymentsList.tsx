"use client";

import clsx from "clsx";
import Link from "next/link";
import { useRouter, useSearchParams } from "next/navigation";
import { useEffect } from "react";
import { usePayments } from "@/api/queries";
import { rememberList } from "@/lib/back";
import { useRowKeys } from "@/lib/keys";
import { formatPaise } from "@/lib/money";
import { duration, moment, useNow } from "@/lib/time";
import { useTitle } from "@/lib/title";
import { FILTERS, STATES, isWaiting } from "@/lib/words";
import { Freshness } from "./Freshness";
import { Button, Code, LoadError, LoadingRows, State, link } from "./ui";

const filterHref = (name: string) => (name ? `/?state=${name}` : "/");

export function PaymentsList() {
  const wanted = useSearchParams().get("state") ?? "";
  const filter = FILTERS.find((f) => f.name === wanted) ?? FILTERS[0];
  const { data, error, isError, isPending, refetch, dataUpdatedAt, hasNextPage, fetchNextPage, isFetchingNextPage } =
    usePayments(filter.states);
  const router = useRouter();
  const now = useNow();
  useTitle("Payments");
  useRowKeys(!isPending);
  useEffect(() => rememberList(filterHref(filter.name), "Payments"), [filter.name]);

  const rows = data?.pages.flatMap((page) => page.items) ?? [];
  const { waiting = 0, deadJobs = 0 } = data?.pages[0] ?? {};

  return (
    <>
      <div className="flex flex-wrap items-baseline justify-between gap-x-6 gap-y-1">
        <h1 className="text-2xl font-semibold">Payments</h1>
        {data && (
          <p className="flex gap-6">
            <Count number={waiting} words="waiting for the bank" href="/?state=waiting" />
            <Count number={deadJobs} words={deadJobs === 1 ? "dead job" : "dead jobs"} href="/dead-jobs" />
          </p>
        )}
      </div>

      <nav aria-label="Filter by state" className="mt-4 flex flex-wrap gap-x-6 border-b border-rule">
        {FILTERS.map((f) => (
          <Link
            key={f.name}
            href={filterHref(f.name)}
            aria-current={f === filter ? "true" : undefined}
            className={clsx(
              "-mb-px flex h-8 items-center border-b-2 pointer-coarse:h-11",
              f === filter ? "border-accent font-medium" : "border-transparent text-ink-muted hover:text-ink",
            )}
          >
            {f.words}
          </Link>
        ))}
      </nav>

      {isError && !data ? (
        <div className="mt-6">
          <LoadError what="The payments could not be loaded." error={error} onRetry={refetch} />
        </div>
      ) : (
        <>
          <table className="w-full border-collapse bg-surface" aria-busy={isPending}>
            <caption className="sr-only">Payments, newest first</caption>
            <thead className="sticky top-0 z-10 bg-paper text-left text-xs text-ink-muted">
              <tr className="shadow-[inset_0_-1px_0_var(--rule)]">
                <th scope="col" className="h-8 px-3 font-medium max-sm:hidden">Time</th>
                <th scope="col" className="h-8 px-3 font-medium max-sm:hidden">Shop</th>
                <th scope="col" className="h-8 px-3 font-medium">Reference</th>
                <th scope="col" className="h-8 px-3 font-medium max-sm:hidden">State</th>
                <th scope="col" className="h-8 px-3 text-right font-medium">Amount</th>
              </tr>
            </thead>
            <tbody>
              {isPending && <LoadingRows columns={["max-sm:hidden", "max-sm:hidden", "", "max-sm:hidden", ""]} />}
              {rows.map((p) => {
                const state = (
                  <State tone={STATES[p.state].tone}>
                    {isWaiting(p.state) ? "Waiting for the bank" : STATES[p.state].words}
                  </State>
                );
                const time = (
                  <time
                    dateTime={p.createdAt}
                    title={`${duration((now - Date.parse(p.createdAt)) / 1000)} ago`}
                    className="tabular-nums"
                  >
                    {moment(p.createdAt)}
                  </time>
                );
                return (
                  <tr
                    key={p.id}
                    onClick={() => router.push(`/payments/${p.id}`)}
                    className="cursor-pointer border-b border-rule align-top focus-within:bg-paper hover:bg-paper"
                  >
                    <td className="px-3 py-1.5 whitespace-nowrap max-sm:hidden pointer-coarse:py-3">{time}</td>
                    <td className="px-3 py-1.5 max-sm:hidden pointer-coarse:py-3">{p.shop}</td>
                    <td className="px-3 py-1.5 pointer-coarse:py-3">
                      <Link
                        data-row
                        href={`/payments/${p.id}`}
                        onClick={(e) => e.stopPropagation()}
                        className="scroll-mt-12 font-medium break-all"
                      >
                        {p.reference}
                      </Link>
                      <span className="mt-1 block sm:hidden">{state}</span>
                    </td>
                    <td className="px-3 py-1.5 max-sm:hidden pointer-coarse:py-3">
                      <span className="flex flex-wrap items-baseline gap-x-3">
                        {state}
                        <Code>{p.state}</Code>
                      </span>
                    </td>
                    <td className="px-3 py-1.5 text-right font-mono whitespace-nowrap tabular-nums pointer-coarse:py-3">
                      {formatPaise(p.amountPaise)}
                      <span className="mt-1 block font-sans text-ink-muted sm:hidden">{time}</span>
                    </td>
                  </tr>
                );
              })}
            </tbody>
          </table>
          {data && rows.length === 0 && (
            <p className="py-8">
              {filter.empty}{" "}
              {filter.name && (
                <Link href="/" className={link}>
                  Show all
                </Link>
              )}
            </p>
          )}
          <div className="mt-3 flex min-h-8 items-center justify-between gap-4">
            <Freshness updatedAt={dataUpdatedAt} failed={isError} />
            {hasNextPage && (
              <Button onClick={() => fetchNextPage()} disabled={isFetchingNextPage}>
                {isFetchingNextPage ? "Loading" : "Load older"}
              </Button>
            )}
          </div>
        </>
      )}
    </>
  );
}

/** Zero is good news and goes nowhere, so it is not a link. */
function Count({ number, words, href }: { number: number; words: string; href: string }) {
  if (number === 0) return <span className="text-ink-muted">0 {words}</span>;
  return (
    <Link href={href} className={link}>
      {number} {words}
    </Link>
  );
}
