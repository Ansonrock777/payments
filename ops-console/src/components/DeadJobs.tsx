"use client";

import Link from "next/link";
import { useEffect, useRef } from "react";
import { toast } from "sonner";
import { type Job, useDeadJobs, useRetry } from "@/api/queries";
import { rememberList } from "@/lib/back";
import { useRowKeys } from "@/lib/keys";
import { moment } from "@/lib/time";
import { useTitle } from "@/lib/title";
import { JOBS } from "@/lib/words";
import { Freshness } from "./Freshness";
import { Button, LoadError, LoadingRows, Mark, link } from "./ui";

export function DeadJobs() {
  const { data: jobs, error, isError, isPending, refetch, dataUpdatedAt } = useDeadJobs();
  const title = useRef<HTMLHeadingElement>(null);
  useTitle("Dead jobs");
  useRowKeys(!isPending);
  useEffect(() => rememberList("/dead-jobs", "Dead jobs"), []);

  const cell = "px-3 py-1.5 pointer-coarse:py-3";
  return (
    <>
      <h1 ref={title} tabIndex={-1} className="text-2xl font-semibold outline-none">
        Dead jobs
      </h1>
      {isError && !jobs ? (
        <div className="mt-6">
          <LoadError what="The dead jobs could not be loaded." error={error} onRetry={refetch} />
        </div>
      ) : (
        <>
          {jobs?.length === 0 ? (
            <p className="mt-4 border-t border-rule py-8">No dead jobs. Nothing needs you.</p>
          ) : (
            <table className="mt-4 w-full border-collapse border-t border-rule bg-surface" aria-busy={isPending}>
              <caption className="sr-only">Dead jobs, the longest waiting first</caption>
              <thead className="sticky top-0 z-10 bg-paper text-left text-xs text-ink-muted">
                <tr className="shadow-[inset_0_-1px_0_var(--rule)]">
                  <th scope="col" className="h-8 px-3 font-medium">Work</th>
                  <th scope="col" className="h-8 px-3 font-medium max-sm:hidden">Payment</th>
                  <th scope="col" className="h-8 px-3 font-medium max-sm:hidden">Last error</th>
                  <th scope="col" className="h-8 px-3 text-right font-medium max-sm:hidden">Tries</th>
                  <th scope="col" className="h-8 px-3 font-medium max-sm:hidden">Stopped</th>
                  <th scope="col" className="h-8 px-3">
                    <span className="sr-only">Action</span>
                  </th>
                </tr>
              </thead>
              <tbody>
                {isPending && (
                  <LoadingRows columns={["", "max-sm:hidden", "max-sm:hidden", "max-sm:hidden", "max-sm:hidden", ""]} />
                )}
                {jobs?.map((job) => (
                  <tr key={job.id} className="border-b border-rule align-top">
                    <td className={cell}>
                      <span className="flex items-baseline gap-2">
                        <Mark tone="dead" />
                        <span className="font-medium">{JOBS[job.type]}</span>
                      </span>
                      <span className="mt-1 block pl-[18px] sm:hidden">
                        <PaymentLink job={job} />
                        <span className="block break-words text-ink-muted">{job.lastError}</span>
                      </span>
                    </td>
                    <td className={`${cell} max-sm:hidden`}>
                      <PaymentLink job={job} row />
                    </td>
                    <td className={`${cell} break-words max-sm:hidden`}>{job.lastError}</td>
                    <td className={`${cell} text-right tabular-nums max-sm:hidden`}>{job.attempts}</td>
                    <td className={`${cell} whitespace-nowrap tabular-nums max-sm:hidden`}>
                      {job.finishedAt && moment(job.finishedAt)}
                    </td>
                    <td className="px-3 py-1 text-right">
                      <Retry job={job} onDone={() => title.current?.focus()} />
                    </td>
                  </tr>
                ))}
              </tbody>
            </table>
          )}
          <div className="mt-3">
            <Freshness updatedAt={dataUpdatedAt} failed={isError} />
          </div>
        </>
      )}
    </>
  );
}

function PaymentLink({ job, row }: { job: Job; row?: boolean }) {
  if (!job.paymentId) return <span className="text-ink-muted">none</span>;
  return (
    <Link data-row={row} href={`/payments/${job.paymentId}`} className={`${link} scroll-mt-12 break-all`}>
      {job.paymentReference}
    </Link>
  );
}

/** One click and no "are you sure?": every job is built to be safe to run twice. */
function Retry({ job, onDone }: { job: Job; onDone: () => void }) {
  const retry = useRetry();
  return (
    <Button
      aria-label={`Retry: ${JOBS[job.type]}${job.paymentReference ? `, ${job.paymentReference}` : ""}`}
      disabled={retry.isPending}
      onClick={() =>
        retry.mutate(job.id, {
          onSuccess: () => {
            toast.success("Job queued again");
            onDone();
          },
          onError: (e) => toast.error(e.message),
        })
      }
    >
      {retry.isPending ? "Retrying" : "Retry"}
    </Button>
  );
}
