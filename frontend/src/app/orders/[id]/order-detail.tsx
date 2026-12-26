"use client";

import Link from "next/link";
import { useState } from "react";
import { GarmentTile } from "@/components/garment";
import { LoadState, useMemberData } from "@/components/member-data";
import { api, errorMessage } from "@/lib/client-api";
import { orderDate, won, type Order } from "@/lib/types";

export function OrderDetail({ id }: { id: string }) {
  const { data: order, error, load } = useMemberData<Order>(`/api/orders/${id}`);
  const [busy, setBusy] = useState(false);
  const [cancelError, setCancelError] = useState("");
  if (!order) return <LoadState error={error} />;
  const canceled = order.status === "CANCELED";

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
      <h1 className="font-display text-4xl font-bold">{canceled ? "취소한 주문입니다" : "주문이 완료됐습니다"}</h1>
      <p className="mt-3 text-muted">
        주문 번호 {order.id}, {orderDate(order.orderedAt)}
      </p>
      <ul className="mt-8 border-t border-ink">
        {order.items.map((item, index) => (
          <li key={index} className="flex gap-4 border-b border-line py-5">
            <GarmentTile
              category={item.category}
              color={item.colorHex}
              seed={item.productId}
              className="h-24 w-20 shrink-0"
            />
            <div className="flex-1">
              <p className="text-sm text-muted">{item.brand}</p>
              <p>{item.name}</p>
              <p className="text-sm text-muted">
                사이즈 {item.size}, {item.quantity}개
              </p>
              {!canceled && (
                <Link
                  href={`/products/${item.productId}#reviews`}
                  aria-label={`${item.name} 리뷰 쓰기`}
                  className="inline-block py-2 text-sm underline underline-offset-4 hover:text-cobalt"
                >
                  리뷰 쓰기
                </Link>
              )}
            </div>
            <p className="font-semibold">{won(item.unitPrice * item.quantity)}</p>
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
              −{won(order.discountPrice)} ({order.couponName})
            </dd>
          </>
        )}
        <dt className="text-muted">{canceled ? "취소 금액" : "결제 금액"}</dt>
        <dd className="text-xl font-semibold">{won(order.totalPrice)} (모의 결제)</dd>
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
        {!canceled && (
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
