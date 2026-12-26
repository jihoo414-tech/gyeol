"use client";

import { useRouter } from "next/navigation";
import { useCallback, useEffect, useState } from "react";
import { LoadState } from "@/components/member-data";
import { useSession } from "@/components/session";
import { api, ApiError, errorMessage } from "@/lib/client-api";
import { orderDate, won, type AvailableCoupon, type Coupon, type MyCoupon } from "@/lib/types";

function CouponInfo({ coupon }: { coupon: Coupon }) {
  return (
    <div className="min-w-0 flex-1">
      <p className="text-2xl font-semibold text-cobalt">
        {coupon.discountType === "FIXED" ? won(coupon.discountValue) : `${coupon.discountValue}%`}
      </p>
      <p className="mt-1">{coupon.name}</p>
      <p className="mt-1 text-sm text-muted">
        {coupon.minOrderPrice > 0 ? `${won(coupon.minOrderPrice)} 이상 주문` : "금액 제한 없음"}
        {coupon.maxDiscountPrice !== null && `, 최대 ${won(coupon.maxDiscountPrice)} 할인`}
      </p>
      <p className="text-sm text-muted">{orderDate(coupon.expiresAt)}까지</p>
    </div>
  );
}

export function CouponList() {
  const router = useRouter();
  const { member } = useSession();
  const memberId = member?.id;
  const [available, setAvailable] = useState<AvailableCoupon[]>();
  const [mine, setMine] = useState<MyCoupon[]>([]);
  const [error, setError] = useState("");
  const [busy, setBusy] = useState(false);

  const load = useCallback(async () => {
    try {
      const [nextAvailable, nextMine] = await Promise.all([
        api<AvailableCoupon[]>("/api/coupons"),
        memberId ? api<MyCoupon[]>("/api/coupons/mine") : [],
      ]);
      setAvailable(nextAvailable);
      setMine(nextMine);
    } catch (e) {
      setError(errorMessage(e));
    }
  }, [memberId]);

  useEffect(() => {
    // eslint-disable-next-line react-hooks/set-state-in-effect -- 응답을 받은 뒤에만 상태를 바꿉니다.
    void load();
  }, [load]);

  async function receive(id: number) {
    setBusy(true);
    setError("");
    try {
      await api(`/api/coupons/${id}/issue`, "POST");
    } catch (e) {
      if (e instanceof ApiError && e.status === 401) {
        router.push("/login?next=/coupons");
        return;
      }
      setError(errorMessage(e));
    } finally {
      setBusy(false);
    }
    await load();
  }

  if (!available) return <LoadState error={error} />;
  return (
    <>
      {error && (
        <p role="alert" className="mt-6 text-alert">
          {error}
        </p>
      )}
      {available.length === 0 ? (
        <p className="py-10 text-muted">지금 받을 수 있는 쿠폰이 없습니다.</p>
      ) : (
        <ul className="mt-8 border-t border-ink">
          {available.map(({ coupon, soldOut, received }) => (
            <li key={coupon.id} className="flex items-center gap-4 border-b border-line py-5">
              <CouponInfo coupon={coupon} />
              <button
                type="button"
                className="btn shrink-0"
                aria-label={`${coupon.name} ${received ? "받음" : soldOut ? "소진" : "받기"}`}
                disabled={busy || received || soldOut}
                onClick={() => receive(coupon.id)}
              >
                {received ? "받음" : soldOut ? "소진" : "받기"}
              </button>
            </li>
          ))}
        </ul>
      )}
      {mine.length > 0 && (
        <section className="mt-16">
          <h2 className="font-display text-2xl font-bold">내 쿠폰</h2>
          <ul className="mt-4 border-t border-ink">
            {mine.map(({ id, coupon, used, expired }) => (
              <li key={id} className="flex items-center gap-4 border-b border-line py-5">
                <CouponInfo coupon={coupon} />
                <span className={`shrink-0 text-sm ${used || expired ? "text-muted" : "font-semibold"}`}>
                  {used ? "사용 완료" : expired ? "기간 만료" : "사용 가능"}
                </span>
              </li>
            ))}
          </ul>
        </section>
      )}
    </>
  );
}
