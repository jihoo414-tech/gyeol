"use client";

import Link from "next/link";
import { useState, type FormEvent } from "react";
import { ErrorText } from "@/components/error-text";
import { useManageArea } from "@/components/manage-area";
import { LoadState, useMemberData } from "@/components/member-data";
import { won } from "@/lib/format";
import type { SalesReport } from "@/lib/types";
import { SalesChart } from "./sales-chart";
import { StockAlert } from "./stock-alert";

const PRESETS = [
  { days: 1, label: "오늘" },
  { days: 7, label: "7일" },
  { days: 30, label: "30일" },
  { days: 90, label: "90일" },
];

/** 오늘부터 daysAgo일 전의 한국 날짜(YYYY-MM-DD) */
function koreanDate(daysAgo = 0) {
  return new Date(Date.now() + 9 * 3_600_000 - daysAgo * 86_400_000).toISOString().slice(0, 10);
}

const minus = (value: number) => won(value === 0 ? 0 : -value);

const presetRange = (days: number) => ({ from: koreanDate(days - 1), to: koreanDate() });

export function SalesDashboard() {
  const area = useManageArea();
  const [range, setRange] = useState(() => presetRange(30));
  const { data, error } = useMemberData<SalesReport>(`/api${area}/sales?${new URLSearchParams(range)}`);
  const loading = !error && data !== undefined && (data.from !== range.from || data.to !== range.to);

  function applyRange(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    const form = new FormData(event.currentTarget);
    setRange({ from: String(form.get("from")), to: String(form.get("to")) });
  }

  return (
    <>
      <h1 className="font-display text-4xl font-bold">매출 현황</h1>
      <div className="mt-6 flex flex-wrap items-end gap-x-8 gap-y-3">
        <div role="group" aria-label="기간" className="flex gap-x-5 text-sm">
          {PRESETS.map(({ days, label }) => {
            const preset = presetRange(days);
            return (
              <button
                key={days}
                type="button"
                aria-pressed={preset.from === range.from && preset.to === range.to}
                onClick={() => setRange(preset)}
                className="min-h-12 cursor-pointer text-muted hover:text-cobalt aria-pressed:font-semibold aria-pressed:text-ink"
              >
                {label}
              </button>
            );
          })}
        </div>
        {/* 기간 버튼을 누르면 날짜 칸도 그 기간으로 바뀌도록 key로 다시 그립니다. */}
        <form key={`${range.from}-${range.to}`} onSubmit={applyRange} className="flex flex-wrap items-end gap-2 text-sm">
          <label>
            시작일
            <input name="from" type="date" required defaultValue={range.from} max={koreanDate()} className="field" />
          </label>
          <label>
            종료일
            <input name="to" type="date" required defaultValue={range.to} max={koreanDate()} className="field" />
          </label>
          <button className="btn">조회</button>
        </form>
      </div>
      {data && <ErrorText className="mt-4">{error}</ErrorText>}
      {!data ? (
        <LoadState error={error} />
      ) : (
        <div aria-busy={loading} className={loading ? "opacity-50" : ""}>
          <Summary report={data} />
          <SalesChart daily={data.daily} />
          <TopProducts products={data.topProducts} />
        </div>
      )}
      <StockAlert />
    </>
  );
}

function Summary({ report: { from, to, summary, returns } }: { report: SalesReport }) {
  // 브랜드 매출에서는 쿠폰 할인과 적립금을 상점이 부담하는 것으로 보고 빼지 않습니다.
  const partner = useManageArea() === "/partner";
  const steps = [
    { label: "상품 금액", value: won(summary.productAmount) },
    ...(partner
      ? []
      : [
          { label: "쿠폰 할인", value: minus(summary.couponDiscount) },
          { label: "적립금 사용", value: minus(summary.usedPoints) },
          { label: "결제 금액", value: won(summary.paid), total: true },
        ]),
    { label: partner ? "반품한 상품" : "반품 환불", value: minus(summary.refunded) },
    { label: "순매출", value: won(summary.netSales), total: true },
  ];
  const returnRate = returns.delivered === 0 ? "-" : `${((returns.returned / returns.delivered) * 100).toFixed(1)}%`;
  return (
    <section aria-label="매출 요약" className="mt-10 grid gap-x-16 gap-y-10 md:grid-cols-2">
      <div>
        <p className="text-sm text-muted">
          {from === to ? from : `${from} ~ ${to}`} 순매출
        </p>
        <p className="mt-1 text-4xl font-semibold sm:text-5xl">{won(summary.netSales)}</p>
        <dl className="mt-8 flex flex-wrap gap-x-10 gap-y-5">
          <Stat label="주문" value={`${summary.orderCount.toLocaleString("ko-KR")}건`} note="취소한 주문 제외" />
          <Stat
            label="취소"
            value={`${summary.canceledCount.toLocaleString("ko-KR")}건`}
            note={won(summary.canceledAmount)}
          />
          <Stat
            label="반품률"
            value={returnRate}
            note={`배송 완료 ${returns.delivered.toLocaleString("ko-KR")}개 중 ${returns.returned.toLocaleString("ko-KR")}개`}
          />
        </dl>
      </div>
      <div>
        <h2 className="font-semibold">순매출 계산</h2>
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
          주문한 날을 기준으로 셉니다. 취소한 주문은 넣지 않고, 반품은 완료되면 주문한 날의 매출에서 뺍니다. 교환은
          매출과 반품률에 영향을 주지 않습니다.
          {partner && " 고객이 쓴 쿠폰과 적립금은 빼지 않습니다."}
        </p>
      </div>
    </section>
  );
}

function Stat({ label, value, note }: { label: string; value: string; note: string }) {
  return (
    <div>
      <dt className="text-sm text-muted">{label}</dt>
      <dd className="text-2xl font-semibold">{value}</dd>
      <dd className="text-sm text-muted">{note}</dd>
    </div>
  );
}

function TopProducts({ products }: { products: SalesReport["topProducts"] }) {
  const area = useManageArea();
  return (
    <section aria-labelledby="top-products" className="mt-12">
      <h2 id="top-products" className="text-xl font-semibold">
        많이 팔린 상품
      </h2>
      {products.length === 0 ? (
        <p className="py-10 text-muted">이 기간에 팔린 상품이 없습니다.</p>
      ) : (
        <>
          <p className="mt-2 text-sm text-muted">
            반품한 수량을 뺀 판매 수량 순서로 10개까지 보여 줍니다. 상품 금액은 쿠폰 할인과 적립금을 빼기 전입니다.
          </p>
          <div className="mt-4 overflow-x-auto">
            <table className="w-full tabular-nums">
              <thead>
                <tr className="border-b border-ink text-left text-sm">
                  <th className="py-2 pr-4">상품</th>
                  <th className="py-2 pr-4 text-right">판매</th>
                  <th className="py-2 pr-4 text-right">반품</th>
                  <th className="py-2 text-right">상품 금액</th>
                </tr>
              </thead>
              <tbody>
                {products.map((product) => (
                  <tr key={product.productId} className="border-b border-line">
                    <td className="py-3 pr-4">
                      <span className="block text-sm text-muted">{product.brand}</span>
                      <Link href={`${area}/products/${product.productId}`} className="hover:text-cobalt">
                        {product.name}
                      </Link>
                    </td>
                    <td className="py-3 pr-4 text-right whitespace-nowrap">{product.sold}개</td>
                    <td className="py-3 pr-4 text-right whitespace-nowrap">{product.returned}개</td>
                    <td className="py-3 text-right whitespace-nowrap">{won(product.amount)}</td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        </>
      )}
    </section>
  );
}
