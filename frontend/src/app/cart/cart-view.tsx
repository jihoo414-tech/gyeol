"use client";

import Link from "next/link";
import { useRouter } from "next/navigation";
import { useState, type FormEvent } from "react";
import { GarmentTile } from "@/components/garment";
import { LoadState, useMemberData } from "@/components/member-data";
import { useSession } from "@/components/session";
import { api, errorMessage } from "@/lib/client-api";
import { couponDiscount, won, type CartLine, type MyCoupon } from "@/lib/types";

export function CartView() {
  const router = useRouter();
  const { refresh } = useSession();
  const { data: lines, error: loadError, load } = useMemberData<CartLine[]>("/api/cart");
  const { data: coupons, load: loadCoupons } = useMemberData<MyCoupon[]>("/api/coupons/mine");
  const [couponId, setCouponId] = useState("");
  const [excluded, setExcluded] = useState<ReadonlySet<number>>(new Set());
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState("");

  if (!lines) return <LoadState error={loadError} />;
  if (lines.length === 0) {
    return (
      <div className="py-16">
        <p className="text-lg">아직 담은 상품이 없습니다.</p>
        <Link href="/products" className="btn mt-6">
          상품 보러 가기
        </Link>
      </div>
    );
  }

  const chosen = lines.filter((line) => !excluded.has(line.id));
  const total = chosen.reduce((sum, line) => sum + line.unitPrice * line.quantity, 0);
  const usable = (coupons ?? []).filter((c) => !c.used && !c.expired);
  // 상품을 빼서 최소 주문 금액에 못 미치면 쿠폰을 적용하지 않습니다.
  const applied = usable.find((c) => String(c.id) === couponId && total >= c.coupon.minOrderPrice);
  const discount = applied ? couponDiscount(applied.coupon, total) : 0;
  const short = chosen.find((line) => line.quantity > line.stock);

  async function change(action: () => Promise<void>) {
    setBusy(true);
    setError("");
    try {
      await action();
    } catch (e) {
      setError(errorMessage(e));
    } finally {
      await Promise.all([load(), loadCoupons(), refresh()]);
      setBusy(false);
    }
  }

  function toggle(id: number) {
    const next = new Set(excluded);
    if (!next.delete(id)) next.add(id);
    setExcluded(next);
  }

  function order(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    const shipping = Object.fromEntries(new FormData(event.currentTarget));
    void change(async () => {
      const created = await api<{ id: number }>("/api/orders", "POST", {
        ...shipping,
        cartItemIds: chosen.map((line) => line.id),
        memberCouponId: applied?.id,
        expectedPrice: total - discount,
      });
      router.push(`/orders/${created.id}`);
    });
  }

  return (
    <div className="mt-8 grid items-start gap-12 lg:grid-cols-[1fr_360px]">
      <ul className="border-t border-ink">
        {lines.map((line) => (
          <li key={line.id} className="flex gap-4 border-b border-line py-5">
            <input
              type="checkbox"
              checked={!excluded.has(line.id)}
              onChange={() => toggle(line.id)}
              aria-label={`${line.name} 주문에 포함`}
              className="mt-1 size-5 shrink-0 accent-cobalt"
            />
            <GarmentTile
              category={line.category}
              color={line.colorHex}
              seed={line.productId}
              imageId={line.imageId}
              sizes="96px"
              className="h-28 w-24 shrink-0"
            />
            <div className="min-w-0 flex-1">
              <p className="text-sm text-muted">{line.brand}</p>
              <Link href={`/products/${line.productId}`} className="underline-offset-4 hover:underline">
                {line.name}
              </Link>
              <p className="text-sm text-muted">사이즈 {line.size}</p>
              <div className="mt-3 flex flex-wrap items-center gap-x-4 gap-y-2">
                <div className="flex items-center border border-line bg-white">
                  <button
                    type="button"
                    aria-label={`${line.name} 수량 줄이기`}
                    className="size-10 cursor-pointer disabled:cursor-not-allowed disabled:text-line"
                    disabled={busy || line.quantity <= 1}
                    onClick={() =>
                      change(() => api(`/api/cart/${line.id}`, "PATCH", { quantity: line.quantity - 1 }))
                    }
                  >
                    −
                  </button>
                  <span className="w-8 text-center tabular-nums">{line.quantity}</span>
                  <button
                    type="button"
                    aria-label={`${line.name} 수량 늘리기`}
                    className="size-10 cursor-pointer disabled:cursor-not-allowed disabled:text-line"
                    disabled={busy || line.quantity >= Math.min(line.stock, 99)}
                    onClick={() =>
                      change(() => api(`/api/cart/${line.id}`, "PATCH", { quantity: line.quantity + 1 }))
                    }
                  >
                    +
                  </button>
                </div>
                <button
                  type="button"
                  aria-label={`${line.name} 삭제`}
                  className="min-h-10 cursor-pointer text-sm text-muted underline underline-offset-4 hover:text-alert"
                  disabled={busy}
                  onClick={() => change(() => api(`/api/cart/${line.id}`, "DELETE"))}
                >
                  삭제
                </button>
                <p className="ml-auto font-semibold">{won(line.unitPrice * line.quantity)}</p>
              </div>
              {line.quantity > line.stock && (
                <p className="mt-2 text-sm text-alert">
                  {line.stock === 0 ? "품절된 상품입니다." : `재고가 ${line.stock}개만 남았습니다.`}
                </p>
              )}
            </div>
          </li>
        ))}
      </ul>
      <form onSubmit={order} className="space-y-5 border-t border-ink pt-5">
        <h2 className="font-display text-xl font-bold">배송 정보</h2>
        <label className="block">
          받는 분
          <input name="receiverName" required maxLength={30} autoComplete="name" className="field" />
        </label>
        <label className="block">
          연락처
          <input
            name="phone"
            type="tel"
            required
            pattern="0\d{1,2}-?\d{3,4}-?\d{4}"
            title="예: 010-1234-5678"
            placeholder="010-1234-5678"
            autoComplete="tel"
            className="field"
          />
        </label>
        <label className="block">
          주소
          <input name="address" required maxLength={200} autoComplete="street-address" className="field" />
        </label>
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
        <dl className="grid grid-cols-[1fr_auto] items-baseline gap-y-2 border-t border-line pt-5">
          <dt>상품 금액 ({chosen.length}종)</dt>
          <dd className="text-right">{won(total)}</dd>
          {applied && (
            <>
              <dt>쿠폰 할인</dt>
              <dd className="text-right text-cobalt">−{won(discount)}</dd>
            </>
          )}
          <dt>결제 금액</dt>
          <dd className="text-right text-2xl font-semibold">{won(total - discount)}</dd>
        </dl>
        {(error || loadError) && (
          <p role="alert" className="text-alert">
            {error || loadError}
          </p>
        )}
        <button className="btn w-full" disabled={busy || chosen.length === 0 || short !== undefined}>
          모의 결제로 주문하기
        </button>
        <p className="text-sm text-muted">실제로 결제되지 않습니다.</p>
      </form>
    </div>
  );
}
