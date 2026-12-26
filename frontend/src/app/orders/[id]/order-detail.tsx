"use client";

import Link from "next/link";
import { useState } from "react";
import { GarmentTile } from "@/components/garment";
import { LoadState, useMemberData } from "@/components/member-data";
import { api, errorMessage } from "@/lib/client-api";
import { ORDER_STATUS, orderDate, SHIPPING_STEPS, won, type Order, type OrderStatus } from "@/lib/types";
import { ItemReturns } from "./item-returns";

const TITLES: Record<OrderStatus, string> = {
  PAID: "주문이 완료됐습니다",
  PREPARING: "배송을 준비하고 있습니다",
  SHIPPING: "배송 중입니다",
  DELIVERED: "배송이 끝났습니다",
  CANCELED: "취소한 주문입니다",
};

export function OrderDetail({ id }: { id: string }) {
  const { data: order, error, load } = useMemberData<Order>(`/api/orders/${id}`);
  const [busy, setBusy] = useState(false);
  const [cancelError, setCancelError] = useState("");
  if (!order) return <LoadState error={error} />;
  const canceled = order.status === "CANCELED";
  const canCancel = order.status === "PAID" || order.status === "PREPARING";
  const step = SHIPPING_STEPS.indexOf(order.status);
  const refunds = order.items.flatMap((item) => item.returns).filter((info) => info.status === "COMPLETED");
  const refundPrice = refunds.reduce((sum, info) => sum + info.refundPrice, 0);
  const refundPoints = refunds.reduce((sum, info) => sum + info.refundPoints, 0);
  const revokedPoints = refunds.reduce((sum, info) => sum + info.revokedPoints, 0);

  async function cancel() {
    if (!window.confirm("주문을 취소할까요? 취소하면 되돌릴 수 없습니다.")) return;
    setBusy(true);
    setCancelError("");
    try {
      await api(`/api/orders/${id}/cancel`, "POST");
    } catch (e) {
      setCancelError(errorMessage(e));
    } finally {
      await load();
      setBusy(false);
    }
  }

  return (
    <>
      <h1 className="font-display text-4xl font-bold">{TITLES[order.status]}</h1>
      <p className="mt-3 text-muted">
        주문 번호 {order.id}, {orderDate(order.orderedAt)}
      </p>
      {!canceled && (
        <ol aria-label="배송 단계" className="mt-8 grid grid-cols-4 gap-2 text-sm">
          {SHIPPING_STEPS.map((status, index) => (
            <li
              key={status}
              aria-current={index === step ? "step" : undefined}
              className={`border-t-4 pt-2 ${index <= step ? "border-cobalt" : "border-line text-muted"} ${index === step ? "font-semibold" : ""}`}
            >
              {ORDER_STATUS[status]}
            </li>
          ))}
        </ol>
      )}
      {order.returnableUntil && order.items.some((item) => item.returnableQuantity > 0) && (
        <p className="mt-6 text-sm text-muted">{orderDate(order.returnableUntil)}까지 반품이나 교환을 신청할 수 있습니다.</p>
      )}
      <ul className="mt-8 border-t border-ink">
        {order.items.map((item) => (
          <li key={item.id} className="flex gap-4 border-b border-line py-5">
            <GarmentTile
              category={item.category}
              color={item.colorHex}
              seed={item.productId}
              imageId={item.imageId}
              sizes="80px"
              className="h-24 w-20 shrink-0"
            />
            <div className="min-w-0 flex-1">
              <div className="flex justify-between gap-4">
                <div className="min-w-0">
                  <p className="text-sm text-muted">{item.brand}</p>
                  <p>{item.name}</p>
                  <p className="text-sm text-muted">
                    사이즈 {item.size}, {item.quantity}개
                  </p>
                </div>
                <p className="shrink-0 font-semibold">{won(item.unitPrice * item.quantity)}</p>
              </div>
              {!canceled && (
                <Link
                  href={`/products/${item.productId}#reviews`}
                  aria-label={`${item.name} 리뷰 쓰기`}
                  className="inline-block py-2 text-sm underline underline-offset-4 hover:text-cobalt"
                >
                  리뷰 쓰기
                </Link>
              )}
              <ItemReturns
                orderId={order.id}
                item={item}
                discounted={order.discountPrice > 0}
                usedPoints={order.usedPoints > 0}
                reload={load}
              />
            </div>
          </li>
        ))}
      </ul>
      <dl className="mt-8 grid grid-cols-[6rem_1fr] gap-y-3">
        <dt className="text-muted">받는 분</dt>
        <dd>{order.receiverName}</dd>
        <dt className="text-muted">연락처</dt>
        <dd>{order.phone}</dd>
        <dt className="text-muted">주소</dt>
        <dd>{order.address}</dd>
        {order.couponName && (
          <>
            <dt className="text-muted">쿠폰 할인</dt>
            <dd>
              −{won(order.discountPrice)} ({order.couponName}){canceled && ", 쿠폰은 돌려드렸습니다"}
            </dd>
          </>
        )}
        {order.usedPoints > 0 && (
          <>
            <dt className="text-muted">적립금 사용</dt>
            <dd>
              −{won(order.usedPoints)}
              {canceled && " (돌려드렸습니다)"}
            </dd>
          </>
        )}
        <dt className="text-muted">{canceled ? "취소 금액" : "결제 금액"}</dt>
        <dd className="text-xl font-semibold">{won(order.totalPrice)} (모의 결제)</dd>
        {(refundPrice > 0 || refundPoints > 0) && (
          <>
            <dt className="text-muted">반품 환불</dt>
            <dd>
              {won(refundPrice)}
              {refundPoints > 0 && `, 적립금 ${won(refundPoints)}`}
            </dd>
          </>
        )}
        {!canceled && order.rewardPoints > 0 && (
          <>
            <dt className="text-muted">구매 적립</dt>
            <dd>
              {won(order.rewardPoints)}
              {order.status !== "DELIVERED" && " (배송이 끝나면 적립)"}
              {revokedPoints > 0 && ` (반품으로 ${won(revokedPoints)} 취소)`}
            </dd>
          </>
        )}
      </dl>
      {cancelError && (
        <p role="alert" className="mt-6 text-alert">
          {cancelError}
        </p>
      )}
      <div className="mt-10 flex flex-wrap items-center gap-6">
        <Link href="/orders" className="btn">
          주문 내역 보기
        </Link>
        {canCancel && (
          <button
            type="button"
            onClick={cancel}
            disabled={busy}
            className="min-h-11 cursor-pointer text-muted underline underline-offset-4 hover:text-alert"
          >
            주문 취소
          </button>
        )}
      </div>
    </>
  );
}
