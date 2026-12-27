"use client";

import { useRouter } from "next/navigation";
import { useEffect, useState, type FormEvent } from "react";
import { AddressFields, addressValues } from "@/components/address-fields";
import { EmptyList } from "@/components/empty-list";
import { ErrorText } from "@/components/error-text";
import { LoadState, useMemberData } from "@/components/member-data";
import { QueueStatus } from "@/components/queue-status";
import { useSession } from "@/components/session";
import { useAction } from "@/components/use-action";
import { LEFT_QUEUE, useQueue } from "@/components/use-queue";
import { api, ApiError } from "@/lib/client-api";
import { won } from "@/lib/format";
import { couponDiscount, type Address, type CartLine, type MyCoupon, type Points } from "@/lib/types";
import { isCanceled, openPaymentWindow } from "@/lib/toss";
import { AddressPicker } from "./address-picker";
import { CartRow } from "./cart-row";

export function CartView() {
  const router = useRouter();
  const { refresh } = useSession();
  const { data: lines, error: loadError, load } = useMemberData<CartLine[]>("/api/cart");
  const { data: coupons, load: loadCoupons } = useMemberData<MyCoupon[]>("/api/coupons/mine");
  const { data: addresses, error: addressError, load: loadAddresses } = useMemberData<Address[]>("/api/addresses");
  // 고르기 전(null)에는 기본 배송지를 씁니다.
  const [addressId, setAddressId] = useState<number | "new" | null>(null);
  const { data: points, load: loadPoints } = useMemberData<Points>("/api/points");
  const [pointInput, setPointInput] = useState("");
  const [couponId, setCouponId] = useState("");
  const [excluded, setExcluded] = useState<ReadonlySet<number>>(new Set());
  // clientKey가 null이면 모의 결제로 주문하는 서버입니다.
  const { data: config, error: configError } = useMemberData<{ clientKey: string | null }>("/api/payments/config");
  const { busy, error, run } = useAction();
  const queue = useQueue();

  useEffect(() => {
    // 결제창에서 뒤로 가기로 돌아오면 버튼이 눌린 채로 되살아나므로 새로 엽니다.
    const reopen = (event: PageTransitionEvent) => event.persisted && window.location.reload();
    window.addEventListener("pageshow", reopen);
    return () => window.removeEventListener("pageshow", reopen);
  }, []);

  if (!lines) return <LoadState error={loadError} />;
  if (lines.length === 0) return <EmptyList text="아직 담은 상품이 없습니다." className="py-16" />;

  const chosen = lines.filter((line) => !excluded.has(line.id));
  const total = chosen.reduce((sum, line) => sum + line.unitPrice * line.quantity, 0);
  const usable = (coupons ?? []).filter((c) => !c.used && !c.expired);
  // 상품을 빼서 최소 주문 금액에 못 미치면 쿠폰을 적용하지 않습니다.
  const applied = usable.find((c) => String(c.id) === couponId && total >= c.coupon.minOrderPrice);
  const discount = applied ? couponDiscount(applied.coupon, total) : 0;
  // 상품이나 쿠폰을 바꿔 쓸 수 있는 금액이 줄면 적립금도 그만큼만 씁니다.
  const balance = Math.max(points?.balance ?? 0, 0);
  const maxPoints = Math.min(balance, total - discount);
  const usedPoints = Math.min(Number(pointInput), maxPoints);
  const payment = total - discount - usedPoints;
  // 적립금으로 모두 냈으면 결제할 것이 없습니다.
  const clientKey = payment > 0 ? config?.clientKey : null;
  // 목록의 맨 앞이 기본 배송지입니다. 고른 배송지가 지워졌을 때도 기본 배송지로 돌아갑니다.
  const saved = addresses ?? [];
  const shipTo = addressId === "new" ? undefined : (saved.find((a) => a.id === addressId) ?? saved[0]);
  const addressLoading = !addresses && !addressError;
  const short = chosen.find((line) => line.quantity > line.stock);

  const change = (action: () => Promise<void>) =>
    run(async () => {
      try {
        await action();
      } finally {
        await Promise.all([load(), loadCoupons(), loadPoints(), refresh()]);
      }
    });

  function toggle(id: number) {
    const next = new Set(excluded);
    if (!next.delete(id)) next.add(id);
    setExcluded(next);
  }

  function order(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    const form = new FormData(event.currentTarget);
    const shipping = shipTo
      ? { receiverName: shipTo.receiverName, phone: shipTo.phone, address: shipTo.address }
      : addressValues(form);
    // 담을 때 받은 구매 시간이 남아 있으면 바로 지나가고, 지났으면 여기서 다시 줄을 섭니다.
    const limitedIds = new Set(chosen.filter((line) => line.release?.opened).map((line) => line.productId));
    void change(async () => {
      try {
        for (const id of limitedIds) {
          const { status } = await queue.enter(id);
          if (status === "SOLD_OUT") throw new ApiError(409, "준비한 수량이 모두 팔렸습니다.");
        }
      } catch (error) {
        if (error === LEFT_QUEUE) return;
        throw error;
      }
      if (!shipTo && form.has("saveAddress")) {
        // 저장한 배송지를 골라 두면, 주문이 실패해 다시 눌러도 같은 배송지가 두 번 저장되지 않습니다.
        const { id } = await api<{ id: number }>("/api/addresses", "POST", shipping);
        await loadAddresses();
        setAddressId(id);
      }
      const request = {
        ...shipping,
        cartItemIds: chosen.map((line) => line.id),
        memberCouponId: applied?.id,
        usedPoints,
        expectedPrice: payment,
      };
      if (clientKey) {
        await pay(clientKey, request);
        return;
      }
      const created = await api<{ id: number }>("/api/orders", "POST", request);
      // 장바구니로 돌아와도 이 화면이 그대로 남아 있으므로, 다음 주문에 이번 쿠폰과 적립금을 쓰지 않게 비웁니다.
      setCouponId("");
      setPointInput("");
      router.push(`/orders/${created.id}`);
    });
  }

  async function pay(key: string, request: object) {
    const { orderUid } = await api<{ orderUid: string }>("/api/payments", "POST", request);
    const orderName = chosen[0].name + (chosen.length > 1 ? ` 외 ${chosen.length - 1}종` : "");
    try {
      await openPaymentWindow(key, { orderUid, orderName, amount: payment });
    } catch (error) {
      const code = (error as { code?: unknown }).code;
      throw new ApiError(
        400,
        isCanceled(code)
          ? "결제를 취소했습니다. 상품은 장바구니에 그대로 있습니다."
          : "결제창을 열지 못했습니다. 잠시 후 다시 시도해 주세요.",
      );
    }
  }

  return (
    <div className="mt-8 grid items-start gap-12 lg:grid-cols-[1fr_360px]">
      <ul className="border-t border-ink">
        {lines.map((line) => (
          <CartRow
            key={line.id}
            line={line}
            included={!excluded.has(line.id)}
            busy={busy}
            onSaleEnd={load}
            onToggle={() => toggle(line.id)}
            onQuantity={(quantity) => change(() => api(`/api/cart/${line.id}`, "PATCH", { quantity }))}
            onDelete={() => change(() => api(`/api/cart/${line.id}`, "DELETE"))}
          />
        ))}
      </ul>
      <form onSubmit={order} className="space-y-5 border-t border-ink pt-5">
        <h2 className="font-display text-xl font-bold">배송 정보</h2>
        {saved.length > 0 && <AddressPicker addresses={saved} selected={shipTo} onSelect={setAddressId} />}
        {addressLoading ? (
          <p role="status" className="text-muted">
            배송지를 불러오는 중입니다
          </p>
        ) : (
          !shipTo && (
            <>
              <AddressFields />
              <label className="flex min-h-11 cursor-pointer items-center gap-3">
                <input type="checkbox" name="saveAddress" defaultChecked className="size-5 accent-cobalt" />
                다음에도 쓰도록 저장
              </label>
            </>
          )
        )}
        <label className="block">
          쿠폰
          <select
            value={applied ? couponId : ""}
            onChange={(event) => setCouponId(event.target.value)}
            disabled={usable.length === 0}
            className="field"
          >
            <option value="">{usable.length === 0 ? "쓸 수 있는 쿠폰이 없습니다" : "사용 안 함"}</option>
            {usable.map(({ id, coupon }) => (
              <option key={id} value={id} disabled={total < coupon.minOrderPrice}>
                {coupon.name}
                {total < coupon.minOrderPrice && ` (${won(coupon.minOrderPrice)} 이상)`}
              </option>
            ))}
          </select>
        </label>
        <div>
          <label htmlFor="points">적립금</label>
          <div className="flex gap-2">
            <input
              id="points"
              inputMode="numeric"
              value={usedPoints || ""}
              onChange={(event) => setPointInput(event.target.value.replace(/\D/g, ""))}
              disabled={maxPoints === 0}
              placeholder="0"
              aria-describedby="points-balance"
              className="field min-w-0 flex-1"
            />
            <button
              type="button"
              disabled={maxPoints === 0}
              onClick={() => setPointInput(String(maxPoints))}
              className="mt-1.5 h-12 shrink-0 cursor-pointer border border-ink px-4 disabled:cursor-not-allowed disabled:border-line disabled:text-muted"
            >
              모두 사용
            </button>
          </div>
          <p id="points-balance" className="mt-1.5 text-sm text-muted">
            쓸 수 있는 적립금 {won(balance)}
          </p>
        </div>
        <dl className="grid grid-cols-[1fr_auto] items-baseline gap-y-2 border-t border-line pt-5">
          <dt>상품 금액 ({chosen.length}종)</dt>
          <dd className="text-right">{won(total)}</dd>
          {applied && (
            <>
              <dt>쿠폰 할인</dt>
              <dd className="text-right text-cobalt">−{won(discount)}</dd>
            </>
          )}
          {usedPoints > 0 && (
            <>
              <dt>적립금 사용</dt>
              <dd className="text-right text-cobalt">−{won(usedPoints)}</dd>
            </>
          )}
          <dt>결제 금액</dt>
          <dd className="text-right text-2xl font-semibold">{won(payment)}</dd>
        </dl>
        {points && (
          <p className="text-sm text-muted">
            배송이 끝나면 {won(Math.floor((payment * points.rewardPercent) / 100))}이 적립됩니다.
          </p>
        )}
        <ErrorText>{error || loadError || configError}</ErrorText>
        <button className="btn w-full" disabled={busy || !config || addressLoading || chosen.length === 0 || short !== undefined}>
          {queue.waiting ? "순서를 기다리는 중" : clientKey ? `${won(payment)} 결제하기` : config?.clientKey ? "주문하기" : "모의 결제로 주문하기"}
        </button>
        <QueueStatus waiting={queue.waiting} onLeave={queue.leave} />
        <p className="text-sm text-muted">{clientKey ? "토스페이먼츠 테스트 결제입니다. 카드에서 돈이 빠져나가지 않습니다." : "실제로 결제되지 않습니다."}</p>
      </form>
    </div>
  );
}
