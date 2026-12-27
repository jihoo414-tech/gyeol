"use client";

import Link from "next/link";
import { ErrorText } from "@/components/error-text";
import { GarmentTile } from "@/components/garment";
import { LoadState, useMemberData } from "@/components/member-data";
import { useAction } from "@/components/use-action";
import { api } from "@/lib/client-api";
import { koreanDateTime, won } from "@/lib/format";
import { ORDER_STATUS, REFUND_STATUS, SHIPPING_STEPS, type Order, type OrderPayment, type OrderStatus } from "@/lib/types";
import { ItemReturns } from "./item-returns";

const TITLES: Record<OrderStatus, string> = {
  PAYMENT_PENDING: "결제를 확인하고 있습니다",
  PAYMENT_FAILED: "결제하지 못한 주문입니다",
  PAID: "주문이 완료됐습니다",
  PREPARING: "배송을 준비하고 있습니다",
  SHIPPING: "배송 중입니다",
  DELIVERED: "배송이 끝났습니다",
  CANCELED: "취소한 주문입니다",
};

export function OrderDetail({ id }: { id: string }) {
  const { data: order, error, load } = useMemberData<Order>(`/api/orders/${id}`);
  const { data: payment, load: loadPayment } = useMemberData<OrderPayment>(`/api/payments/orders/${id}`);
  const { busy, error: cancelError, run } = useAction();
  if (!order) return <LoadState error={error} />;
  const unpaid = order.status === "PAYMENT_PENDING" || order.status === "PAYMENT_FAILED";
  const canceled = order.status === "CANCELED" || order.status === "PAYMENT_FAILED";
  const step = SHIPPING_STEPS.indexOf(order.status);
  const refunds = order.items.flatMap((item) => item.returns).filter((info) => info.status === "COMPLETED");
  const refundPrice = refunds.reduce((sum, info) => sum + info.refundPrice, 0);
  const refundPoints = refunds.reduce((sum, info) => sum + info.refundPoints, 0);
  const revokedPoints = refunds.reduce((sum, info) => sum + info.revokedPoints, 0);

  function cancel() {
    if (!window.confirm("주문을 취소할까요? 취소하면 되돌릴 수 없습니다.")) return;
    void run(async () => {
      try {
        await api(`/api/orders/${id}/cancel`, "POST");
      } finally {
        await Promise.all([load(), loadPayment()]);
      }
    });
  }

  return (
    <>
      <h1 className="font-display text-4xl font-bold">{TITLES[order.status]}</h1>
      <p className="mt-3 text-muted">
        주문 번호 {order.id}, {koreanDateTime(order.orderedAt)}
      </p>
      {unpaid && (
        <p className="mt-6 text-sm text-muted">
          {canceled
            ? "결제가 승인되지 않아 돈이 빠져나가지 않았습니다. 상품은 장바구니에 다시 담아 두었습니다."
            : "결제사의 답을 기다리고 있습니다. 끝나면 이 주문에 바로 반영됩니다."}
        </p>
      )}
      {!canceled && !unpaid && (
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
      {order.platformShipping && !canceled && !unpaid && (
        <p className="mt-6 text-sm text-muted">여러 브랜드의 상품을 모아 플랫폼이 한 번에 배송합니다.</p>
      )}
      {order.returnableUntil && order.items.some((item) => item.returnableQuantity > 0) && (
        <p className="mt-6 text-sm text-muted">{koreanDateTime(order.returnableUntil)}까지 반품이나 교환을 신청할 수 있습니다.</p>
      )}
      <ul className="mt-8 border-t border-ink">
        {order.items.map((item) => (
          <li key={item.id} className="flex gap-4 border-b border-line py-5">
            <GarmentTile product={{ ...item, id: item.productId }} sizes="80px" className="h-24 w-20 shrink-0" />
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
              {!canceled &&
                !unpaid &&
                (item.onSale ? (
                  <Link
                    href={`/products/${item.productId}#reviews`}
                    aria-label={`${item.name} 리뷰 쓰기`}
                    className="inline-block py-2 text-sm underline underline-offset-4 hover:text-cobalt"
                  >
                    리뷰 쓰기
                  </Link>
                ) : (
                  <p className="py-2 text-sm text-muted">판매를 멈춘 상품이라 리뷰를 쓸 수 없습니다.</p>
                ))}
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
        <dt className="text-muted">{order.status === "CANCELED" ? "취소 금액" : "결제 금액"}</dt>
        <dd className="text-xl font-semibold">{won(order.totalPrice)}
          {payment && !unpaid && ` (${payment.method ?? "모의 결제"})`}
        </dd>
        {payment && payment.refunds.length > 0 && (
          <>
            <dt className="text-muted">카드 환불</dt>
            <dd>
              {payment.refunds.map((refund, index) => (
                <span key={index} className="block">
                  {won(refund.amount)}, {refund.reason}{" "}
                  <span className="text-muted">
                    ({refund.status === "FAILED" ? "환불이 늦어지고 있습니다" : REFUND_STATUS[refund.status]})
                  </span>
                </span>
              ))}
            </dd>
          </>
        )}
        {(refundPrice > 0 || refundPoints > 0) && (
          <>
            <dt className="text-muted">반품 환불</dt>
            <dd>
              {won(refundPrice)}
              {refundPoints > 0 && `, 적립금 ${won(refundPoints)}`}
            </dd>
          </>
        )}
        {!canceled && !unpaid && order.rewardPoints > 0 && (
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
      <ErrorText className="mt-6">{cancelError}</ErrorText>
      <div className="mt-10 flex flex-wrap items-center gap-6">
        <Link href="/orders" className="btn">
          주문 내역 보기
        </Link>
        {order.cancelable && (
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
