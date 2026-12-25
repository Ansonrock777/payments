import { useInfiniteQuery, useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { isWaiting } from "@/lib/words";
import { answer, api } from "./client";
import type { components } from "./schema";

/** The API's description calls every field optional. In truth all are always there, and only N may be null. */
type Full<T, N extends keyof T = never> = {
  [K in keyof T]-?: K extends N ? NonNullable<T[K]> | null : NonNullable<T[K]>;
};
type Schemas = components["schemas"];

export type Payment = Full<Schemas["PaymentRow"]>;
export type Step = Full<Schemas["PaymentStep"], "from">;
export type Job = Full<Schemas["JobView"], "paymentId" | "paymentReference" | "lastError" | "finishedAt">;
export type State = Payment["state"];
export type Cause = Step["cause"];
export type JobType = Job["type"];

type Page = Omit<Full<Schemas["PaymentPage"]>, "items"> & { items: Payment[] };
type Detail = Omit<
  Full<Schemas["PaymentDetail"], "failureReason" | "bankPaymentId" | "captureReference" | "refundReference">,
  "payment" | "history" | "jobs"
> & { payment: Payment; history: Step[]; jobs: Job[] };

/** Quick while something is waiting, slow otherwise. The library stops by itself when the tab is hidden. */
const every = (busy: boolean) => (busy ? 3_000 : 15_000);

export function usePayments(states: State[]) {
  return useInfiniteQuery({
    queryKey: ["payments", states],
    initialPageParam: undefined as string | undefined,
    queryFn: ({ pageParam }) =>
      answer(api.GET("/admin/payments", { params: { query: { state: states, before: pageParam } } })) as Promise<Page>,
    getNextPageParam: (page) => (page.more ? page.items.at(-1)?.id : undefined),
    refetchInterval: ({ state }) => every((state.data?.pages[0]?.waiting ?? 0) > 0),
  });
}

export function usePayment(id: string) {
  return useQuery({
    queryKey: ["payment", id],
    queryFn: () => answer(api.GET("/admin/payments/{id}", { params: { path: { id } } })) as Promise<Detail>,
    refetchInterval: ({ state }) => {
      const data = state.data;
      return every(
        data !== undefined &&
          (isWaiting(data.payment.state) || data.jobs.some((j) => j.status === "RUNNING" || j.attempts > 0 && j.status === "READY")),
      );
    },
  });
}

export function useDeadJobs() {
  return useQuery({
    queryKey: ["dead-jobs"],
    queryFn: () => answer(api.GET("/jobs/dead")) as Promise<Job[]>,
    refetchInterval: every(false),
  });
}

export function useRetry() {
  const client = useQueryClient();
  return useMutation({
    mutationFn: (id: number) => answer(api.POST("/jobs/{id}/retry", { params: { path: { id } } })),
    // Also after an error: "somebody else was faster" means that our list is old.
    onSettled: () => client.invalidateQueries(),
  });
}
