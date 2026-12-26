import type { Metadata } from "next";
import { OrderList } from "./order-list";

export const metadata: Metadata = { title: "주문 내역" };

export default function OrdersPage() {
  return (
    <div className="mx-auto max-w-3xl px-4 pt-12">
      <h1 className="font-display text-4xl font-bold">주문 내역</h1>
      <OrderList />
    </div>
  );
}
