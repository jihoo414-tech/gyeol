"use client";

import Link from "next/link";
import { useRouter } from "next/navigation";
import { useState, type FormEvent } from "react";
import { AddressFields, addressValues } from "@/components/address-fields";
import { GarmentTile } from "@/components/garment";
import { LoadState, useMemberData } from "@/components/member-data";
import { useSession } from "@/components/session";
import { api, errorMessage } from "@/lib/client-api";
import { couponDiscount, orderDate, won, type Address, type CartLine, type MyCoupon } from "@/lib/types";

const addressOption =
  "flex cursor-pointer items-start gap-3 border border-line bg-white p-3 has-checked:border-ink has-focus-visible:outline-2 has-focus-visible:outline-cobalt";

export function CartView() {
  const router = useRouter();
  const { refresh } = useSession();
  const { data: lines, error: loadError, load } = useMemberData<CartLine[]>("/api/cart");
  const { data: coupons, load: loadCoupons } = useMemberData<MyCoupon[]>("/api/coupons/mine");
  const { data: addresses, error: addressError, load: loadAddresses } = useMemberData<Address[]>("/api/addresses");
  // 고르기 전(null)에는 기본 배송지를 씁니다.
  const [addressId, setAddressId] = useState<number | "new" | null>(null);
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
  // 목록의 맨 앞이 기본 배송지입니다. 고른 배송지가 지워졌을 때도 기본 배송지로 돌아갑니다.
  const saved = addresses ?? [];
  const shipTo = addressId === "new" ? undefined : (saved.find((a) => a.id === addressId) ?? saved[0]);
  const addressLoading = !addresses && !addressError;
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
    const form = new FormData(event.currentTarget);
    const shipping = shipTo
      ? { receiverName: shipTo.receiverName, phone: shipTo.phone, address: shipTo.address }
      : addressValues(form);
    void change(async () => {
      if (!shipTo && form.has("saveAddress")) {
        // 저장한 배송지를 골라 두면, 주문이 실패해 다시 눌러도 같은 배송지가 두 번 저장되지 않습니다.
        const { id } = await api<{ id: number }>("/api/addresses", "POST", shipping);
        await loadAddresses();
        setAddressId(id);
      }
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
                    disabled={busy || line.quantity >= Math.min(line.stock, line.release?.limitPerMember ?? 99)}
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
              {line.release && (
                <p className="mt-2 text-sm text-cobalt">
                  {!line.release.opened && `${orderDate(line.release.opensAt)} 발매, `}한 사람당{" "}
                  {line.release.limitPerMember}개까지
                </p>
              )}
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
        {saved.length > 0 && (
          <fieldset>
            <legend className="sr-only">배송지 선택</legend>
            <div className="max-h-96 space-y-2 overflow-y-auto">
              {saved.map((a) => (
                <label key={a.id} className={addressOption}>
                  <input
                    type="radio"
                    name="addressId"
                    checked={shipTo?.id === a.id}
                    onChange={() => setAddressId(a.id)}
                    className="mt-1 size-4 shrink-0 accent-cobalt"
                  />
                  <span className="min-w-0 wrap-anywhere">
                    <span className="font-semibold">{a.receiverName}</span>
                    {a.isDefault && <span className="ml-2 text-sm text-cobalt">기본 배송지</span>}
                    <span className="block text-sm text-muted">{a.phone}</span>
                    <span className="block text-sm">{a.address}</span>
                  </span>
                </label>
              ))}
              <label className={addressOption}>
                <input
                  type="radio"
                  name="addressId"
                  checked={!shipTo}
                  onChange={() => setAddressId("new")}
                  className="mt-1 size-4 shrink-0 accent-cobalt"
                />
                새 배송지 입력
              </label>
            </div>
            <Link
              href="/addresses"
              className="inline-flex min-h-11 items-center text-sm underline underline-offset-4 hover:text-cobalt"
            >
              배송지 관리
            </Link>
          </fieldset>
        )}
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
        <button className="btn w-full" disabled={busy || addressLoading || chosen.length === 0 || short !== undefined}>
          모의 결제로 주문하기
        </button>
        <p className="text-sm text-muted">실제로 결제되지 않습니다.</p>
      </form>
    </div>
  );
}
