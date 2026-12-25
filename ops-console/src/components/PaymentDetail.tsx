"use client";

import Link from "next/link";
import { useRouter } from "next/navigation";
import { useEffect } from "react";
import { type Job, usePayment } from "@/api/queries";
import { cameFrom } from "@/lib/back";
import { useEscape } from "@/lib/keys";
import { formatPaise } from "@/lib/money";
import { useTitle } from "@/lib/title";
import { JOBS, STATES, jobStatus } from "@/lib/words";
import { Freshness } from "./Freshness";
import { Timeline } from "./Timeline";
import { Code, LoadError, State, link } from "./ui";

export function PaymentDetail({ id }: { id: string }) {
  const { data, error, isError, isPending, refetch, dataUpdatedAt } = usePayment(id);
  const router = useRouter();
  useTitle(data ? data.payment.reference : "Payment");
  useEffect(() => {
    cameFrom.opened = `/payments/${id}`;
  }, [id]);
  useEscape(() => router.push(cameFrom.href));

  return (
    <>
      <Link href={cameFrom.href} className={link}>
        Back to {cameFrom.words.toLowerCase()}
      </Link>
      {isPending && <Loading />}
      {isError && !data && (
        <div className="mt-6">
          <LoadError what="This payment could not be loaded." error={error} onRetry={refetch} />
        </div>
      )}
      {data && (
        <>
          <header className="mt-4 flex flex-wrap items-start justify-between gap-x-6 gap-y-3 border-b border-rule pb-4">
            <div>
              <h1 className="text-2xl font-semibold">
                <span className="tabular-nums">{formatPaise(data.payment.amountPaise)}</span>{" "}
                <span className="font-normal break-all">{data.payment.reference}</span>
              </h1>
              <p className="mt-1 text-ink-muted">{data.payment.shop}</p>
            </div>
            {/* role="status": a screen reader hears a new state, but never the seconds that go by. */}
            <p role="status" className="flex flex-wrap items-center gap-x-3 gap-y-1">
              <State tone={STATES[data.payment.state].tone} soft>
                {STATES[data.payment.state].words}
              </State>
              <Code>{data.payment.state}</Code>
            </p>
          </header>

          <div className="mt-6 grid gap-x-12 gap-y-8 min-[900px]:grid-cols-[1fr_380px]">
            <section aria-labelledby="happened">
              <h2 id="happened" className="mb-4 text-base/6 font-semibold">
                What happened
              </h2>
              <Timeline history={data.history} ahead={Date.parse(data.now) - dataUpdatedAt} />
            </section>
            <div className="space-y-8">
              <section aria-labelledby="references">
                <h2 id="references" className="mb-3 text-base/6 font-semibold">
                  Bank references
                </h2>
                <dl className="grid grid-cols-[6rem_1fr] gap-y-2">
                  <Reference name="Payment" value={data.bankPaymentId} />
                  <Reference name="Capture" value={data.captureReference} />
                  <Reference name="Refund" value={data.refundReference} />
                  {data.failureReason && (
                    <>
                      <dt className="text-ink-muted">Bank said</dt>
                      <dd className="break-words">{data.failureReason}</dd>
                    </>
                  )}
                </dl>
              </section>
              <section aria-labelledby="work">
                <h2 id="work" className="mb-3 text-base/6 font-semibold">
                  Background work
                </h2>
                {data.jobs.length === 0 && <p className="text-ink-muted">None.</p>}
                <ul className="divide-y divide-rule border-y border-rule empty:hidden">
                  {data.jobs.map((job) => (
                    <Work key={job.id} job={job} now={data.now} />
                  ))}
                </ul>
              </section>
            </div>
          </div>
          <div className="mt-8">
            <Freshness updatedAt={dataUpdatedAt} failed={isError} />
          </div>
        </>
      )}
    </>
  );
}

function Reference({ name, value }: { name: string; value: string | null }) {
  return (
    <>
      <dt className="text-ink-muted">{name}</dt>
      <dd className={value ? "font-mono break-all" : "text-ink-muted"}>{value ?? "not yet"}</dd>
    </>
  );
}

function Work({ job, now }: { job: Job; now: string }) {
  const inTrouble = job.status === "DEAD" || (job.status === "READY" && job.attempts > 0);
  return (
    <li className="py-2">
      <div className="flex flex-wrap items-baseline justify-between gap-x-4">
        <span className={inTrouble ? "font-medium" : ""}>{JOBS[job.type]}</span>
        {job.status === "DEAD" ? (
          <State tone="dead">{jobStatus(job, now)}</State>
        ) : (
          <span className="text-ink-muted tabular-nums">{jobStatus(job, now)}</span>
        )}
      </div>
      {job.lastError && job.status !== "DONE" && <p className="break-words text-ink-muted">{job.lastError}</p>}
      {job.status === "DEAD" && (
        <Link href="/dead-jobs" className={link}>
          Go to dead jobs
        </Link>
      )}
    </li>
  );
}

function Loading() {
  return (
    <div role="status" className="mt-6 space-y-4">
      <span className="sr-only">Loading the payment</span>
      {["w-64 h-6", "w-40 h-3", "w-80 h-3", "w-72 h-3", "w-80 h-3"].map((size, i) => (
        <span key={i} aria-hidden className={`loading block max-w-full ${size}`} />
      ))}
    </div>
  );
}
