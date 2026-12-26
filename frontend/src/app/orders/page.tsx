import type { Metadata } from "next";
import Link from "next/link";
import { OrderList } from "./order-list";

export const metadata: Metadata = { title: "주문 내역" };

export default function OrdersPage() {
  return (
    <div className="mx-auto max-w-3xl px-4 pt-12">
      <div className="flex flex-wrap items-baseline justify-between gap-x-6">
        <h1 className="font-display text-4xl font-bold">주문 내역</h1>
        <div className="flex flex-wrap gap-x-5">
          <Link href="/grade" className="py-2 underline underline-offset-4 hover:text-cobalt">
            회원 등급
          </Link>
          <Link href="/questions" className="py-2 underline underline-offset-4 hover:text-cobalt">
            내 문의
          </Link>
          <Link href="/addresses" className="py-2 underline underline-offset-4 hover:text-cobalt">
            배송지 관리
          </Link>
        </div>
      </div>
      <OrderList />
    </div>
  );
}
