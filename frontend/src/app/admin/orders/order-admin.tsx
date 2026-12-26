"use client";

import { useState } from "react";
import { LoadState, useMemberData } from "@/components/member-data";
import { Pager } from "@/components/pager";
import { api } from "@/lib/client-api";
import { ORDER_STATUS, orderDate, won, type Order, type OrderStatus, type Page } from "@/lib/types";
import { ResultText } from "../result-text";
import { useAction } from "../use-action";

const FILTERS: { value: OrderStatus | ""; label: string }[] = [
  { value: "", label: "전체" },
  ...(Object.keys(ORDER_STATUS) as OrderStatus[]).map((value) => ({ value, label: ORDER_STATUS[value] })),
];

/** 상태마다 누를 수 있는 다음 단계. 없는 상태는 더 바꿀 수 없습니다. */
const NEXT: Partial<Record<OrderStatus, { status: OrderStatus; label: string }>> = {
  PAID: { status: "PREPARING", label: "배송 준비 시작" },
  PREPARING: { status: "SHIPPING", label: "배송 시작" },
  SHIPPING: { status: "DELIVERED", label: "배송 완료" },
};

export function OrderAdmin() {
  const [status, setStatus] = useState<OrderStatus | "">("");
  const [page, setPage] = useState(0);
  const params = new URLSearchParams({ page: String(page), ...(status && { status }) });
  const { data, error, load } = useMemberData<Page<Order>>(`/api/admin/orders?${params}`);
  const { busy, result, run } = useAction();

  return (
    <>
      <h1 className="font-display text-4xl font-bold">주문 관리</h1>
      <div role="group" aria-label="주문 상태" className="mt-6 flex flex-wrap gap-x-5 text-sm">
        {FILTERS.map((filter) => (
          <button
            key={filter.value}
            type="button"
            aria-pressed={filter.value === status}
            onClick={() => {
              setStatus(filter.value);
              setPage(0);
            }}
            className="min-h-11 cursor-pointer text-muted hover:text-cobalt aria-pressed:font-semibold aria-pressed:text-ink"
          >
            {filter.label}
          </button>
        ))}
      </div>
      {result?.ok === false && <ResultText result={result} />}
      {error && data && (
        <p role="alert" className="text-alert">
          {error}
        </p>
      )}
      {!data ? (
        <LoadState error={error} />
      ) : data.items.length === 0 ? (
        <p className="py-10 text-muted">해당하는 주문이 없습니다.</p>
      ) : (
        <ul className="mt-2 border-t border-ink">
          {data.items.map((order) => {
            const next = NEXT[order.status];
            return (
              <li key={order.id} className="flex flex-wrap items-center gap-x-6 gap-y-3 border-b border-line py-5">
                <div className="min-w-60 flex-1">
                  <p className="text-sm text-muted">
                    주문 {order.id}, {orderDate(order.orderedAt)}
                  </p>
                  {order.items.map((item, index) => (
                    <p key={index}>
                      {item.name} <span className="text-sm text-muted">({item.size}, {item.quantity}개)</span>
                    </p>
                  ))}
                  <p className="text-sm text-muted">
                    {order.receiverName}, {order.phone}, {order.address}
                  </p>
                </div>
                <div className="sm:text-right">
                  <p className={order.status === "CANCELED" ? "text-alert" : "font-semibold"}>
                    {ORDER_STATUS[order.status]}
                  </p>
                  <p>{won(order.totalPrice)}</p>
                </div>
                {next && (
                  <button
                    type="button"
                    className="btn"
                    disabled={busy}
                    onClick={() =>
                      run(async () => {
                        try {
                          await api(`/api/admin/orders/${order.id}/status`, "PUT", { status: next.status });
                        } finally {
                          // 고객이 먼저 취소했을 수도 있으니 실패해도 목록을 새로 읽습니다.
                          await load();
                        }
                      })
                    }
                  >
                    {next.label}
                  </button>
                )}
              </li>
            );
          })}
        </ul>
      )}
      {data && <Pager label="주문 페이지" page={page} totalPages={data.totalPages} onChange={setPage} />}
    </>
  );
}
