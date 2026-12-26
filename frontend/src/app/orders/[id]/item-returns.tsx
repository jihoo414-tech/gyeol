"use client";

import { useState, type FormEvent } from "react";
import { api, errorMessage } from "@/lib/client-api";
import { orderDate, RETURN_REASON, RETURN_STATUS, won, type OrderItem, type ReturnReason } from "@/lib/types";

/** 주문 상품 한 줄의 반품 상태와 신청 양식 */
export function ItemReturns({
  orderId,
  item,
  discounted,
  reload,
}: {
  orderId: number;
  item: OrderItem;
  discounted: boolean;
  reload: () => Promise<void>;
}) {
  const [open, setOpen] = useState(false);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState("");

  async function submit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    const form = new FormData(event.currentTarget);
    setBusy(true);
    setError("");
    try {
      await api(`/api/orders/${orderId}/returns`, "POST", {
        orderItemId: item.id,
        quantity: Number(form.get("quantity")),
        reason: form.get("reason"),
        detail: form.get("detail"),
      });
      setOpen(false);
    } catch (e) {
      setError(errorMessage(e));
    } finally {
      await reload();
      setBusy(false);
    }
  }

  return (
    <>
      {item.returns.length > 0 && (
        <ul aria-label={`${item.name} 반품 내역`} className="mt-3 space-y-2 text-sm">
          {item.returns.map((info) => (
            <li key={info.id} className="border-l-4 border-line pl-3">
              <p>
                <strong className={info.status === "REJECTED" ? "text-alert" : ""}>{RETURN_STATUS[info.status]}</strong>{" "}
                {info.quantity}개, {RETURN_REASON[info.reason]}
              </p>
              {info.status !== "REJECTED" && (
                <p>
                  {info.status === "COMPLETED" ? "환불 금액" : "환불 예정 금액"} {won(info.refundPrice)}
                </p>
              )}
              {info.rejectReason && <p>거절 사유: {info.rejectReason}</p>}
              <p className="text-muted">
                {orderDate(info.requestedAt)} 신청
                {info.processedAt && `, ${orderDate(info.processedAt)} 처리`}
              </p>
            </li>
          ))}
        </ul>
      )}
      {error && (
        <p role="alert" className="mt-3 text-sm text-alert">
          {error}
        </p>
      )}
      {item.returnableQuantity > 0 && !open && (
        <button
          type="button"
          aria-label={`${item.name} 반품 신청`}
          onClick={() => setOpen(true)}
          className="min-h-11 cursor-pointer text-sm underline underline-offset-4 hover:text-cobalt"
        >
          반품 신청
        </button>
      )}
      {item.returnableQuantity > 0 && open && (
        <form aria-label={`${item.name} 반품 신청`} onSubmit={submit} className="mt-4 space-y-4">
          <label className="block">
            반품 수량
            <select name="quantity" defaultValue={item.returnableQuantity} className="field">
              {Array.from({ length: item.returnableQuantity }, (_, index) => (
                <option key={index} value={index + 1}>
                  {index + 1}개
                </option>
              ))}
            </select>
          </label>
          <label className="block">
            반품 사유
            <select name="reason" required defaultValue="" className="field">
              <option value="" disabled>
                선택해 주세요
              </option>
              {(Object.keys(RETURN_REASON) as ReturnReason[]).map((reason) => (
                <option key={reason} value={reason}>
                  {RETURN_REASON[reason]}
                </option>
              ))}
            </select>
          </label>
          <label className="block">
            자세한 내용 (선택)
            <textarea name="detail" maxLength={500} rows={3} className="field h-auto py-2" />
          </label>
          {discounted && (
            <p className="text-sm text-muted">
              쿠폰 할인은 상품 금액 비율로 나눠 환불 금액에서 빼고, 쓴 쿠폰은 돌아오지 않습니다.
            </p>
          )}
          <div className="flex items-center gap-6">
            <button type="submit" className="btn" disabled={busy}>
              신청하기
            </button>
            <button
              type="button"
              onClick={() => setOpen(false)}
              className="min-h-11 cursor-pointer text-muted underline underline-offset-4"
            >
              닫기
            </button>
          </div>
        </form>
      )}
    </>
  );
}
