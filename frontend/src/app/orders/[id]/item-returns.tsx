"use client";

import { useState, type FormEvent } from "react";
import { useMemberData } from "@/components/member-data";
import { api, errorMessage } from "@/lib/client-api";
import {
  orderDate,
  RETURN_REASON,
  returnStatus,
  won,
  type OrderItem,
  type ProductDetail,
  type ReturnReason,
} from "@/lib/types";

type Kind = "반품" | "교환";

/** 바꿀 사이즈 고르기. 재고가 없는 사이즈는 고를 수 없습니다. */
function SizeField({ item }: { item: OrderItem }) {
  const { data, error } = useMemberData<ProductDetail>(`/api/products/${item.productId}`);
  if (error) {
    return (
      <p role="alert" className="text-sm text-alert">
        바꿀 사이즈를 불러오지 못했습니다. 판매가 끝난 상품이면 교환 대신 반품을 신청해 주세요.
      </p>
    );
  }
  const sizes = data?.options.filter((option) => option.size !== item.size) ?? [];
  if (data && !sizes.some((option) => option.stock > 0)) {
    return <p className="text-sm text-alert">지금 바꿀 수 있는 다른 사이즈가 없습니다.</p>;
  }
  return (
    <label className="block">
      바꿀 사이즈
      <select key={data ? "ready" : "loading"} name="exchangeSize" required defaultValue="" className="field">
        <option value="" disabled>
          {data ? "선택해 주세요" : "불러오는 중입니다"}
        </option>
        {sizes.map((option) => (
          <option key={option.id} value={option.size} disabled={option.stock === 0}>
            {option.size} {option.stock === 0 ? "(품절)" : `(${option.stock}개 남음)`}
          </option>
        ))}
      </select>
    </label>
  );
}

/** 주문 상품 한 줄의 반품, 교환 상태와 신청 양식 */
export function ItemReturns({
  orderId,
  item,
  discounted,
  usedPoints,
  reload,
}: {
  orderId: number;
  item: OrderItem;
  discounted: boolean;
  usedPoints: boolean;
  reload: () => Promise<void>;
}) {
  const [kind, setKind] = useState<Kind | null>(null);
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
        // 고를 사이즈가 없을 때 빈 값을 보내야 서버가 반품으로 받지 않고 막습니다.
        exchangeSize: kind === "교환" ? (form.get("exchangeSize") ?? "") : null,
      });
      setKind(null);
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
        <ul aria-label={`${item.name} 반품, 교환 내역`} className="mt-3 space-y-2 text-sm">
          {item.returns.map((info) => (
            <li key={info.id} className="border-l-4 border-line pl-3">
              <p>
                <strong className={info.status === "REJECTED" ? "text-alert" : ""}>{returnStatus(info)}</strong>{" "}
                {info.quantity}개, {RETURN_REASON[info.reason]}
                {info.exchangeSize !== null && `, ${item.size} → ${info.exchangeSize}`}
              </p>
              {info.status !== "REJECTED" && info.exchangeSize === null && (
                <p>
                  {info.status === "COMPLETED" ? "환불 금액" : "환불 예정 금액"} {won(info.refundPrice)}
                  {info.refundPoints > 0 && `, 적립금 ${won(info.refundPoints)}`}
                </p>
              )}
              {info.revokedPoints > 0 && <p>구매 적립 {won(info.revokedPoints)} 취소</p>}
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
      {item.returnableQuantity > 0 && !kind && (
        <div className="flex gap-6">
          {(["반품", "교환"] as const).map((value) => (
            <button
              key={value}
              type="button"
              aria-label={`${item.name} ${value} 신청`}
              onClick={() => setKind(value)}
              className="min-h-11 cursor-pointer text-sm underline underline-offset-4 hover:text-cobalt"
            >
              {value} 신청
            </button>
          ))}
        </div>
      )}
      {item.returnableQuantity > 0 && kind && (
        <form aria-label={`${item.name} ${kind} 신청`} onSubmit={submit} className="mt-4 space-y-4">
          {kind === "교환" && <SizeField item={item} />}
          <label className="block">
            {kind} 수량
            <select name="quantity" defaultValue={item.returnableQuantity} className="field">
              {Array.from({ length: item.returnableQuantity }, (_, index) => (
                <option key={index} value={index + 1}>
                  {index + 1}개
                </option>
              ))}
            </select>
          </label>
          <label className="block">
            {kind} 사유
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
          {kind === "교환" && (
            <p className="text-sm text-muted">교환한 상품은 다시 반품하거나 교환할 수 없습니다.</p>
          )}
          {kind === "반품" && discounted && (
            <p className="text-sm text-muted">
              쿠폰 할인은 상품 금액 비율로 나눠 환불 금액에서 빼고, 쓴 쿠폰은 돌아오지 않습니다.
            </p>
          )}
          {kind === "반품" && (
            <p className="text-sm text-muted">
              {usedPoints && "쓴 적립금은 상품 금액 비율로 나눠 적립금으로 돌려드립니다. "}
              반품이 완료되면 이 상품으로 쌓인 적립금은 취소됩니다.
            </p>
          )}
          <div className="flex items-center gap-6">
            <button type="submit" className="btn" disabled={busy}>
              신청하기
            </button>
            <button
              type="button"
              onClick={() => setKind(null)}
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
