"use client";

import { useState } from "react";
import { ErrorText } from "@/components/error-text";
import { LoadState, useMemberData } from "@/components/member-data";
import { minusWon, won } from "@/lib/format";
import type { MonthlySettlement } from "@/lib/types";
import { BrandSettlementView } from "./brand-settlement";
import { MonthPicker, monthLabel, thisMonth } from "./month-picker";

type Picked = { id: number; name: string };

export function SettlementAdmin() {
  const [month, setMonth] = useState(thisMonth);
  const [brand, setBrand] = useState<Picked | null>(null);
  return (
    <>
      <h1 className="font-display text-4xl font-bold">정산{brand && `: ${brand.name}`}</h1>
      {brand && (
        <button type="button" className="text-btn mt-3 hover:text-cobalt" onClick={() => setBrand(null)}>
          모든 브랜드 보기
        </button>
      )}
      <MonthPicker month={month} onChange={setMonth} />
      {brand ? (
        <BrandSettlementView key={brand.id} path={`/api/admin/settlements/${brand.id}`} month={month} />
      ) : (
        <BrandTable month={month} onPick={setBrand} />
      )}
    </>
  );
}

function BrandTable({ month, onPick }: { month: string; onPick: (brand: Picked) => void }) {
  const { data, error } = useMemberData<MonthlySettlement>(`/api/admin/settlements?month=${month}`);
  if (!data) return <LoadState error={error} />;
  const loading = !error && data.month !== month;
  const { total } = data;
  return (
    <div aria-busy={loading} className={loading ? "opacity-50" : ""}>
      <ErrorText className="mt-4">{error}</ErrorText>
      <dl className="mt-8 flex flex-wrap gap-x-16 gap-y-5">
        <div>
          <dt className="text-sm text-muted">
            {monthLabel(data.month)} 정산 금액{!data.closed && " (집계 중)"}
          </dt>
          <dd className="mt-1 text-4xl font-semibold">{won(total.payout)}</dd>
        </div>
        <div>
          <dt className="text-sm text-muted">판매 수수료</dt>
          <dd className="mt-1 text-4xl font-semibold">{won(total.commission)}</dd>
        </div>
      </dl>
      <p className="mt-6 text-sm text-muted">
        배송이 끝나고 반품 신청 기간 7일이 지난 주문을 확정한 달에 정산합니다. 고객이 쓴 쿠폰과 적립금은 상점이
        부담하므로 빼지 않습니다. 수수료율은 브랜드 메뉴에서 바꿉니다.
      </p>
      {data.brands.length === 0 ? (
        <p className="py-10 text-muted">이 달에 확정한 주문이 없습니다.</p>
      ) : (
        <div className="mt-6 overflow-x-auto">
          <table className="w-full tabular-nums">
            <thead>
              <tr className="border-b border-ink text-left text-sm whitespace-nowrap">
                <th className="py-2 pr-4">브랜드</th>
                <th className="py-2 pr-4 text-right">주문</th>
                <th className="py-2 pr-4 text-right">상품 금액</th>
                <th className="py-2 pr-4 text-right">반품</th>
                <th className="py-2 pr-4 text-right">수수료</th>
                <th className="py-2 text-right">정산 금액</th>
              </tr>
            </thead>
            <tbody>
              {data.brands.map(({ brandId, brand, amount }) => (
                <tr key={brandId} className="border-b border-line">
                  <td className="min-w-32 pr-4">
                    <button
                      type="button"
                      className="min-h-12 cursor-pointer text-left underline underline-offset-4 hover:text-cobalt"
                      onClick={() => onPick({ id: brandId, name: brand })}
                    >
                      {brand}
                    </button>
                  </td>
                  <td className="py-3 pr-4 text-right whitespace-nowrap">
                    {amount.orderCount.toLocaleString("ko-KR")}건
                  </td>
                  <td className="py-3 pr-4 text-right whitespace-nowrap">{won(amount.sales)}</td>
                  <td className="py-3 pr-4 text-right whitespace-nowrap">{minusWon(amount.refunded)}</td>
                  <td className="py-3 pr-4 text-right whitespace-nowrap">{minusWon(amount.commission)}</td>
                  <td className="py-3 text-right font-semibold whitespace-nowrap">{won(amount.payout)}</td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      )}
    </div>
  );
}
