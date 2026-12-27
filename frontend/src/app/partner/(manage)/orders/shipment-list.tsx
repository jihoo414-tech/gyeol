"use client";

import { useState } from "react";
import { NextStepButton, STATUS_FILTERS } from "@/app/admin/orders/next-step";
import { ResultText } from "@/app/admin/result-text";
import { ErrorText } from "@/components/error-text";
import { FilterButtons } from "@/components/filter-buttons";
import { LoadState, useMemberData } from "@/components/member-data";
import { Pager } from "@/components/pager";
import { useAction } from "@/components/use-action";
import { koreanDateTime, won } from "@/lib/format";
import { ORDER_STATUS, type BrandShipment, type OrderStatus, type Page } from "@/lib/types";

export function ShipmentList() {
  const [status, setStatus] = useState<OrderStatus | "">("");
  const [page, setPage] = useState(0);
  const params = new URLSearchParams({ page: String(page), ...(status && { status }) });
  const { data, error, load } = useMemberData<Page<BrandShipment>>(`/api/partner/shipments?${params}`);
  const action = useAction();

  return (
    <>
      <h1 className="font-display text-4xl font-bold">주문 관리</h1>
      <p className="mt-3 text-muted">
        이 브랜드의 상품만 보입니다. 금액은 고객이 쓴 쿠폰과 적립금을 빼기 전입니다.
      </p>
      <FilterButtons
        label="배송 상태"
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
          {data.items.map((shipment) => (
            <li key={shipment.id} className="flex flex-wrap items-center gap-x-6 gap-y-3 border-b border-line py-5">
              <div className="min-w-60 flex-1">
                <p className="text-sm text-muted">
                  주문 {shipment.orderId}, {koreanDateTime(shipment.orderedAt)}
                </p>
                {shipment.items.map((item, index) => (
                  <p key={index}>
                    {item.name}{" "}
                    <span className="text-sm text-muted">
                      ({item.size}, {item.quantity}개)
                    </span>
                  </p>
                ))}
                <p className="text-sm text-muted">
                  {shipment.platformShipping
                    ? "다른 브랜드 상품이 함께 있어 플랫폼이 한 번에 배송합니다."
                    : `${shipment.receiverName}, ${shipment.phone}, ${shipment.address}`}
                </p>
              </div>
              <div className="sm:text-right">
                <p className={shipment.status === "CANCELED" ? "text-alert" : "font-semibold"}>
                  {ORDER_STATUS[shipment.status]}
                </p>
                <p>{won(shipment.productAmount)}</p>
              </div>
              {!shipment.platformShipping && (
                <NextStepButton
                  url={`/api/partner/shipments/${shipment.id}/status`}
                  status={shipment.status}
                  action={action}
                  reload={load}
                />
              )}
            </li>
          ))}
        </ul>
      )}
      {data && <Pager label="주문 페이지" page={page} totalPages={data.totalPages} onChange={setPage} />}
    </>
  );
}
