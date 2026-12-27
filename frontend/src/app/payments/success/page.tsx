import type { Metadata } from "next";
import { Suspense } from "react";
import { LoadState } from "@/components/member-data";
import { ConfirmPayment } from "./confirm-payment";

export const metadata: Metadata = { title: "결제 확인" };

export default function PaymentSuccessPage() {
  return (
    <div className="mx-auto max-w-3xl px-4 pt-12">
      <Suspense fallback={<LoadState error="" />}>
        <ConfirmPayment />
      </Suspense>
    </div>
  );
}
