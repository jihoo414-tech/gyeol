"use client";

import Link from "next/link";
import { LoadState, useMemberData } from "@/components/member-data";
import { won } from "@/lib/format";
import type { MyGrade } from "@/lib/types";

export function GradeView() {
  const { data, error } = useMemberData<MyGrade>("/api/grade");
  if (!data) return <LoadState error={error} />;

  const { purchasePrice, periodMonths, tiers } = data;
  const index = tiers.findIndex((tier) => tier.grade === data.grade);
  const current = tiers[index];
  const next = tiers.at(index + 1);

  return (
    <>
      <section aria-label="내 등급" className="mt-8 border-t border-ink pt-6">
        <p className="text-4xl font-semibold text-cobalt">{current.label}</p>
        <p className="mt-2">
          최근 {periodMonths}개월 구매 금액 <span className="font-semibold">{won(purchasePrice)}</span>
        </p>
        {next ? (
          <>
            <progress
              aria-label={`${next.label} 등급까지 진행`}
              value={purchasePrice}
              max={next.minPurchasePrice}
              className="mt-5 block h-2 w-full appearance-none [&::-moz-progress-bar]:bg-cobalt [&::-webkit-progress-bar]:bg-line [&::-webkit-progress-value]:bg-cobalt"
            />
            <p className="mt-2">
              {won(next.minPurchasePrice - purchasePrice)} 더 구매하면 {next.label} 등급이 됩니다.
            </p>
          </>
        ) : (
          <p className="mt-2">가장 높은 등급입니다.</p>
        )}
      </section>

      <section className="mt-14">
        <h2 className="font-display text-2xl font-bold">등급별 혜택</h2>
        <table className="mt-4 w-full border-t border-ink text-left">
          <thead className="text-sm text-muted">
            <tr className="border-b border-line">
              <th scope="col" className="py-3 pr-4 font-normal">
                등급
              </th>
              <th scope="col" className="py-3 pr-4 font-normal">
                구매 금액
              </th>
              <th scope="col" className="py-3 text-right font-normal">
                적립률
              </th>
            </tr>
          </thead>
          <tbody>
            {tiers.map((tier) => (
              <tr
                key={tier.grade}
                aria-current={tier === current || undefined}
                className="border-b border-line aria-[current=true]:font-semibold aria-[current=true]:text-cobalt"
              >
                <th scope="row" className="py-4 pr-4 font-[inherit]">
                  {tier.label}
                </th>
                <td className="py-4 pr-4">
                  {tier.minPurchasePrice === 0 ? "제한 없음" : `${won(tier.minPurchasePrice)} 이상`}
                </td>
                <td className="py-4 text-right">{tier.pointRate}%</td>
              </tr>
            ))}
          </tbody>
        </table>
        <ul className="mt-5 list-disc space-y-1 pl-5 text-sm text-muted">
          <li>배송이 끝난 주문의 결제 금액을 더하고, 반품으로 환불한 금액은 뺍니다.</li>
          <li>등급은 바로 바뀝니다. 오래된 주문이 기간에서 빠지면 내려갈 수 있습니다.</li>
          <li>적립률은 주문할 때의 등급으로 정합니다.</li>
        </ul>
        <Link href="/coupons" className="btn mt-8">
          등급 쿠폰 보러 가기
        </Link>
      </section>
    </>
  );
}
