import type { Metadata } from "next";
import Link from "next/link";
import { CouponList } from "./coupon-list";

export const metadata: Metadata = { title: "쿠폰" };

export default function CouponsPage() {
  return (
    <div className="mx-auto max-w-3xl px-4 pt-12">
      <h1 className="font-display text-4xl font-bold">쿠폰</h1>
      <p className="mt-3 text-muted">받은 쿠폰은 장바구니에서 주문할 때 한 장씩 쓸 수 있습니다.</p>
      <Link href="/grade" className="inline-block py-2 underline underline-offset-4 hover:text-cobalt">
        내 등급 보기
      </Link>
      <CouponList />
    </div>
  );
}
