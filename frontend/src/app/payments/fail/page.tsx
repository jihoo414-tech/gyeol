import type { Metadata } from "next";
import Link from "next/link";
import { Suspense } from "react";
import { FailReason } from "./fail-reason";

export const metadata: Metadata = { title: "결제 실패" };

export default function PaymentFailPage() {
  return (
    <div className="mx-auto max-w-3xl px-4 pt-12">
      <h1 className="font-display text-4xl font-bold">결제하지 못했습니다</h1>
      <Suspense fallback={null}>
        <FailReason />
      </Suspense>
      <p className="mt-2 text-muted">결제되지 않았고, 상품은 장바구니에 그대로 있습니다.</p>
      <Link href="/cart" className="btn mt-8">
        장바구니로 가기
      </Link>
    </div>
  );
}
