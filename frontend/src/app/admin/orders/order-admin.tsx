"use client";

import { useState } from "react";
import { ErrorText } from "@/components/error-text";
import { FilterButtons } from "@/components/filter-buttons";
import { LoadState, useMemberData } from "@/components/member-data";
import { Pager } from "@/components/pager";
import { useAction } from "@/components/use-action";
import { koreanDateTime, won } from "@/lib/format";
import { ORDER_STATUS, type Order, type OrderStatus, type Page } from "@/lib/types";
import { ResultText } from "../result-text";
import { NextStepButton, STATUS_FILTERS } from "./next-step";

export function OrderAdmin() {
  const [status, setStatus] = useState<OrderStatus | "">("");
  const [page, setPage] = useState(0);
  const params = new URLSearchParams({ page: String(page), ...(status && { status }) });
  const { data, error, load } = useMemberData<Page<Order>>(`/api/admin/orders?${params}`);
  const action = useAction();

  return (
    <>
      <h1 className="font-display text-4xl font-bold">주문 관리</h1>
      <p className="mt-3 text-muted">
        한 브랜드만 있는 주문은 브랜드 담당자도 배송할 수 있습니다. 여러 브랜드가 섞인 주문은 여기에서 한 번에 배송합니다.
      </p>
      <FilterButtons
        label="주문 상태"
        items={STATUS_FILTERS}
        value={status}
        onChange={(next) => {
          setStatus(next);
          setPage(0);
        }}
      />
      {action.result?.ok === false && <ResultText result={action.result} />}
      {data && <ErrorText>{error}</ErrorText>}
      {!data ? (
        <LoadState error={error} />
      ) : data.items.length === 0 ? (
        <p className="py-10 text-muted">해당하는 주문이 없습니다.</p>
      ) : (
        <ul className="mt-2 border-t border-ink">
          {data.items.map((order) => (
            <li key={order.id} className="flex flex-wrap items-center gap-x-6 gap-y-3 border-b border-line py-5">
              <div className="min-w-60 flex-1">
                <p className="text-sm text-muted">
                  주문 {order.id}, {koreanDateTime(order.orderedAt)}
                  {order.platformShipping && <span className="text-cobalt"> · 플랫폼 배송</span>}
                </p>
                {order.items.map((item) => (
                  <p key={item.id}>
                    {item.name}{" "}
                    <span className="text-sm text-muted">
                      ({item.brand}, {item.size}, {item.quantity}개)
                    </span>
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
              <NextStepButton
                url={`/api/admin/orders/${order.id}/status`}
                status={order.status}
                action={action}
                reload={load}
              />
            </li>
          ))}
        </ul>
      )}
      {data && <Pager label="주문 페이지" page={page} totalPages={data.totalPages} onChange={setPage} />}
    </>
  );
}
