"use client";

import { useState } from "react";
import { ErrorText } from "@/components/error-text";
import { LoadState, useMemberData } from "@/components/member-data";
import { Pager } from "@/components/pager";
import { koreanDateTime, minusWon, won } from "@/lib/format";
import type { BrandSettlement } from "@/lib/types";
import { monthLabel } from "./month-picker";

/** 한 브랜드의 한 달 정산. 관리자와 브랜드 담당자가 함께 씁니다. */
export function BrandSettlementView({ path, month }: { path: string; month: string }) {
  const [paging, setPaging] = useState({ month, page: 0 });
  // 달을 바꾸면 첫 페이지부터 봅니다.
  const page = paging.month === month ? paging.page : 0;
  const { data, error } = useMemberData<BrandSettlement>(
    `${path}?${new URLSearchParams({ month, page: String(page) })}`,
  );
  if (!data) return <LoadState error={error} />;

  const { amount, pending, lines } = data;
  const loading = !error && (data.month !== month || lines.page !== page);
  const steps = [
    { label: "상품 금액", value: won(amount.sales) },
    { label: "반품한 상품", value: minusWon(amount.refunded) },
    { label: "판매 수수료", value: minusWon(amount.commission) },
    { label: "정산 금액", value: won(amount.payout), total: true },
  ];
  return (
    <div aria-busy={loading} className={loading ? "opacity-50" : ""}>
      <ErrorText className="mt-4">{error}</ErrorText>
      <section aria-label="정산 요약" className="mt-8 grid gap-x-16 gap-y-10 md:grid-cols-2">
        <div>
          <p className="text-sm text-muted">
            {monthLabel(data.month)} 정산 금액{!data.closed && " (집계 중)"}
          </p>
          <p className="mt-1 text-4xl font-semibold sm:text-5xl">{won(amount.payout)}</p>
          <dl className="mt-8 flex flex-wrap gap-x-10 gap-y-5">
            <div>
              <dt className="text-sm text-muted">확정한 주문</dt>
              <dd className="text-2xl font-semibold">{amount.orderCount.toLocaleString("ko-KR")}건</dd>
            </div>
            <div>
              <dt className="text-sm text-muted">아직 확정 전</dt>
              <dd className="text-2xl font-semibold">{won(pending.payout)}</dd>
              <dd className="text-sm text-muted">
                주문 {pending.orderCount.toLocaleString("ko-KR")}건, 수수료를 뺀 금액
              </dd>
            </div>
            <div>
              <dt className="text-sm text-muted">지금 수수료율</dt>
              <dd className="text-2xl font-semibold">{data.commissionRate}%</dd>
            </div>
          </dl>
        </div>
        <div>
          <h2 className="font-semibold">정산 금액 계산</h2>
          <dl className="mt-3 border-t border-ink tabular-nums">
            {steps.map((step) => (
              <div
                key={step.label}
                className={`flex justify-between gap-4 border-b border-line py-2 ${step.total ? "font-semibold" : ""}`}
              >
                <dt>{step.label}</dt>
                <dd>{step.value}</dd>
              </div>
            ))}
          </dl>
          <p className="mt-3 text-sm text-muted">
            배송이 끝나고 반품 신청 기간 7일이 지나면 확정하고, 확정한 달에 정산합니다. 반품이나 교환을 처리하고 있으면
            끝난 뒤에 확정합니다. 수수료는 주문할 때의 수수료율로 계산하고, 고객이 쓴 쿠폰과 적립금은 빼지 않습니다.
          </p>
        </div>
      </section>
      <section aria-labelledby="settlement-lines" className="mt-12">
        <h2 id="settlement-lines" className="text-xl font-semibold">
          확정한 주문
        </h2>
        {lines.items.length === 0 ? (
          <p className="py-10 text-muted">이 달에 확정한 주문이 없습니다.</p>
        ) : (
          <div className="mt-4 overflow-x-auto">
            <table className="w-full tabular-nums">
              <thead>
                <tr className="border-b border-ink text-left text-sm whitespace-nowrap">
                  <th className="py-2 pr-4">주문</th>
                  <th className="py-2 pr-4 text-right">상품 금액</th>
                  <th className="py-2 pr-4 text-right">반품</th>
                  <th className="py-2 pr-4 text-right">수수료</th>
                  <th className="py-2 text-right">정산 금액</th>
                </tr>
              </thead>
              <tbody>
                {lines.items.map((line) => (
                  <tr key={line.orderId} className="border-b border-line whitespace-nowrap">
                    <td className="py-3 pr-4">
                      주문 {line.orderId}
                      <span className="block text-sm text-muted">{koreanDateTime(line.confirmedAt)} 확정</span>
                    </td>
                    <td className="py-3 pr-4 text-right">{won(line.sales)}</td>
                    <td className="py-3 pr-4 text-right">{minusWon(line.refunded)}</td>
                    <td className="py-3 pr-4 text-right">
                      {minusWon(line.commission)}
                      <span className="block text-sm text-muted">{line.commissionRate}%</span>
                    </td>
                    <td className="py-3 text-right font-semibold">{won(line.payout)}</td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        )}
        <Pager
          label="정산 주문 페이지"
          page={page}
          totalPages={lines.totalPages}
          onChange={(next) => setPaging({ month, page: next })}
        />
      </section>
    </div>
  );
}
