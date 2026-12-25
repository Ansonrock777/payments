"use client";

import { Suspense } from "react";
import { AppShell } from "@/components/AppShell";
import { PaymentsList } from "@/components/PaymentsList";

/** Suspense, because the address with the filter is only known in the browser. */
export default function PaymentsPage() {
  return (
    <Suspense>
      <AppShell>
        <PaymentsList />
      </AppShell>
    </Suspense>
  );
}
