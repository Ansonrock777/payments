"use client";

import { useParams } from "next/navigation";
import { Suspense } from "react";
import { AppShell } from "@/components/AppShell";
import { PaymentDetail } from "@/components/PaymentDetail";

function Payment() {
  const { id } = useParams<{ id: string }>();
  return <PaymentDetail id={id} />;
}

/** Suspense, because the ID in the address is only known in the browser. */
export default function PaymentPage() {
  return (
    <Suspense>
      <AppShell>
        <Payment />
      </AppShell>
    </Suspense>
  );
}
