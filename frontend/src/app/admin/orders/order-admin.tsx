"use client";

import { useState } from "react";
import { ErrorText } from "@/components/error-text";
import { FilterButtons } from "@/components/filter-buttons";
import { LoadState, useMemberData } from "@/components/member-data";
import { Pager } from "@/components/pager";
import { useAction } from "@/components/use-action";
import { koreanDateTime, won } from "@/lib/format";
import { ORDER_STATUS, type Order, type OrderItem, type OrderStatus, type Page } from "@/lib/types";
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
        여러 브랜드를 함께 주문하면 브랜드마다 따로 배송합니다. 주문의 상태는 가장 늦은 배송을 따릅니다.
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
          {data.items.map((order) => {
            const single = order.shipments.length === 1;
            return (
              <li key={order.id} className="border-b border-line py-5">
                <div className="flex flex-wrap items-center gap-x-6 gap-y-3">
                  <div className="min-w-60 flex-1">
                    <p className="text-sm text-muted">
                      주문 {order.id}, {koreanDateTime(order.orderedAt)}
                    </p>
                    {single && <Items items={order.items} />}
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
                  {single && <NextStepButton shipment={order.shipments[0]} action={action} reload={load} />}
                </div>
                {!single &&
                  order.shipments.map((shipment) => (
                    <div
                      key={shipment.id}
                      role="group"
                      aria-label={`${shipment.brand} 배송`}
                      className="mt-3 flex flex-wrap items-center gap-x-6 gap-y-3 border-l-4 border-line pl-4"
                    >
                      <div className="min-w-60 flex-1">
                        <p className="text-sm text-muted">{shipment.brand}</p>
                        <Items items={order.items.filter((item) => item.shipmentId === shipment.id)} />
                      </div>
                      <p className={shipment.status === "CANCELED" ? "text-alert" : ""}>
                        {ORDER_STATUS[shipment.status]}
                      </p>
                      <NextStepButton shipment={shipment} brand={shipment.brand} action={action} reload={load} />
                    </div>
                  ))}
              </li>
            );
          })}
        </ul>
      )}
      {data && <Pager label="주문 페이지" page={page} totalPages={data.totalPages} onChange={setPage} />}
    </>
  );
}

function Items({ items }: { items: OrderItem[] }) {
  return items.map((item) => (
    <p key={item.id}>
      {item.name}{" "}
      <span className="text-sm text-muted">
        ({item.size}, {item.quantity}개)
      </span>
    </p>
  ));
}
