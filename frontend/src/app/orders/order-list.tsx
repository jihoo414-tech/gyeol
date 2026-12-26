"use client";

import Link from "next/link";
import { LoadState, useMemberData } from "@/components/member-data";
import { ORDER_STATUS, orderDate, won, type Order } from "@/lib/types";

export function OrderList() {
  const { data: orders, error } = useMemberData<Order[]>("/api/orders");
  if (!orders) return <LoadState error={error} />;
  if (orders.length === 0) {
    return (
      <div className="py-16">
        <p className="text-lg">아직 주문한 상품이 없습니다.</p>
        <Link href="/products" className="btn mt-6">
          상품 보러 가기
        </Link>
      </div>
    );
  }
  return (
    <ul className="mt-8 border-t border-ink">
      {orders.map((order) => (
        <li key={order.id} className="border-b border-line">
          <Link href={`/orders/${order.id}`} className="flex items-center justify-between gap-6 py-5 hover:text-cobalt">
            <span>
              <span className="block text-sm text-muted">{orderDate(order.orderedAt)}
                {" "}
                <span className={order.status === "CANCELED" ? "text-alert" : "text-ink"}>
                  {ORDER_STATUS[order.status]}
                </span>
              </span>
              {order.items[0].name}
              {order.items.length > 1 && ` 외 ${order.items.length - 1}종`}
            </span>
            <strong className="shrink-0">{won(order.totalPrice)}</strong>
          </Link>
        </li>
      ))}
    </ul>
  );
}
