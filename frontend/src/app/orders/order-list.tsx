"use client";

import Link from "next/link";
import { LoadState, useMemberData } from "@/components/member-data";
import { ORDER_STATUS, orderDate, returnStatus, won, type Order } from "@/lib/types";

/** 처리 중인 반품이나 교환을 먼저 보여 주고, 거절된 신청은 주문 상세에서만 보여 줍니다. */
function returnLabel(order: Order) {
  const returns = order.items.flatMap((item) => item.returns);
  const shown =
    returns.find((info) => info.status === "REQUESTED") ?? returns.find((info) => info.status === "COMPLETED");
  return shown ? `, ${returnStatus(shown)}` : "";
}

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
                  {returnLabel(order)}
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
