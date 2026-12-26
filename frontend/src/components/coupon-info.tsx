import { koreanDateTime, won } from "@/lib/format";
import type { Coupon } from "@/lib/types";

export function CouponInfo({ coupon }: { coupon: Coupon }) {
  return (
    <div className="min-w-0 flex-1">
      <p className="text-2xl font-semibold text-cobalt">
        {coupon.discountType === "FIXED" ? won(coupon.discountValue) : `${coupon.discountValue}%`}
      </p>
      <p className="mt-1">{coupon.name}</p>
      {coupon.minGrade !== "BRONZE" && (
        <p className="mt-1 text-sm font-semibold">{coupon.minGradeLabel} 등급부터 받을 수 있음</p>
      )}
      <p className="mt-1 text-sm text-muted">
        {coupon.minOrderPrice > 0 ? `${won(coupon.minOrderPrice)} 이상 주문` : "금액 제한 없음"}
        {coupon.maxDiscountPrice !== null && `, 최대 ${won(coupon.maxDiscountPrice)} 할인`}
      </p>
      <p className="text-sm text-muted">{koreanDateTime(coupon.expiresAt)}까지</p>
    </div>
  );
}
