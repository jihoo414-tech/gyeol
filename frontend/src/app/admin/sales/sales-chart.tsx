"use client";

import { useState, type KeyboardEvent, type PointerEvent } from "react";
import { won } from "@/lib/format";
import type { DailySales } from "@/lib/types";

const MAX_DAILY_BARS = 92;

const compactWon = new Intl.NumberFormat("ko-KR", { notation: "compact", maximumFractionDigits: 1 });

/** 날짜는 이미 한국 날짜라서 시간대를 바꾸지 않고 글자만 나눕니다. */
function dayLabel(date: string) {
  const [, month, day] = date.split("-").map(Number);
  return `${month}월 ${day}일`;
}

/** 기간이 길면 막대가 너무 가늘어지므로 달마다 묶습니다. */
function toBars(daily: DailySales[]) {
  if (daily.length <= MAX_DAILY_BARS) {
    return daily.map((d) => ({ label: dayLabel(d.date), netSales: d.netSales, orderCount: d.orderCount }));
  }
  const months = new Map<string, { label: string; netSales: number; orderCount: number }>();
  for (const d of daily) {
    const [year, month] = d.date.split("-").map(Number);
    const label = `${year}년 ${month}월`;
    const sum = months.get(label) ?? { label, netSales: 0, orderCount: 0 };
    months.set(label, {
      label,
      netSales: sum.netSales + d.netSales,
      orderCount: sum.orderCount + d.orderCount,
    });
  }
  return [...months.values()];
}

/** 눈금이 1, 2, 5로 시작하는 수가 되도록 올립니다. */
function niceMax(value: number) {
  const unit = 10 ** Math.floor(Math.log10(value));
  return ([1, 2, 5].find((step) => step * unit >= value) ?? 10) * unit;
}

export function SalesChart({ daily }: { daily: DailySales[] }) {
  const [picked, setPicked] = useState<number | null>(null);
  const bars = toBars(daily);
  const unit = daily.length <= MAX_DAILY_BARS ? "일별" : "월별";
  const highest = Math.max(...bars.map((bar) => bar.netSales));
  const active = picked === null ? null : Math.min(picked, bars.length - 1);

  function move(event: KeyboardEvent) {
    const last = bars.length - 1;
    const next = {
      ArrowLeft: Math.max(0, (active ?? last + 1) - 1),
      ArrowRight: Math.min(last, (active ?? -1) + 1),
      Home: 0,
      End: last,
    }[event.key];
    if (next === undefined) return;
    event.preventDefault();
    setPicked(next);
  }

  function point(event: PointerEvent<HTMLDivElement>) {
    const box = event.currentTarget.getBoundingClientRect();
    const index = Math.floor(((event.clientX - box.left) / box.width) * bars.length);
    setPicked(Math.max(0, Math.min(bars.length - 1, index)));
  }

  const max = highest > 0 ? niceMax(highest) : 0;
  const center = active === null ? 0 : ((active + 0.5) / bars.length) * 100;

  return (
    <section aria-labelledby="sales-chart" className="mt-12">
      <h2 id="sales-chart" className="text-xl font-semibold">
        {unit} 순매출
      </h2>
      {max === 0 ? (
        <p className="py-10 text-muted">이 기간에는 매출이 없습니다.</p>
      ) : (
        <div className="mt-8 flex gap-3 text-xs text-muted tabular-nums">
          <div aria-hidden className="flex h-52 flex-col justify-between text-right leading-none">
            {[max, max / 2, 0].map((tick) => (
              <span key={tick} className="-my-1.5">
                {compactWon.format(tick)}
              </span>
            ))}
          </div>
          <div className="min-w-0 flex-1">
            <div
              role="group"
              tabIndex={0}
              aria-label={`${unit} 순매출 그래프. 왼쪽과 오른쪽 화살표 키로 옮겨 볼 수 있습니다.`}
              onKeyDown={move}
              onBlur={() => setPicked(null)}
              onPointerDown={point}
              onPointerMove={point}
              onPointerLeave={() => setPicked(null)}
              className="relative flex h-52 items-end border-b border-muted"
            >
              <span aria-hidden className="absolute inset-x-0 top-0 border-t border-line" />
              <span aria-hidden className="absolute inset-x-0 top-1/2 border-t border-line" />
              {bars.map((bar, index) => (
                <div key={bar.label} aria-hidden className="relative flex h-full flex-1 items-end justify-center px-px">
                  <span
                    style={{ height: `${(bar.netSales / max) * 100}%` }}
                    className={`w-full max-w-6 rounded-t-sm ${index === active ? "bg-ink" : "bg-cobalt"}`}
                  />
                </div>
              ))}
              <div aria-live="polite">
                {active !== null && (
                  <p
                    style={{ left: `${center}%`, transform: `translateX(-${center}%)` }}
                    className="pointer-events-none absolute bottom-full mb-1 bg-ink px-3 py-2 whitespace-nowrap text-white"
                  >
                    <strong className="block text-sm">{won(bars[active].netSales)}</strong>
                    {bars[active].label}, 주문 {bars[active].orderCount}건
                  </p>
                )}
              </div>
            </div>
            <div aria-hidden className="mt-2 flex justify-between">
              <span>{bars[0].label}</span>
              {bars.length > 1 && <span>{bars[bars.length - 1].label}</span>}
            </div>
          </div>
        </div>
      )}
      {max > 0 && (
        <details className="mt-4">
          <summary className="min-h-11 cursor-pointer py-2 text-sm text-muted hover:text-cobalt">표로 보기</summary>
          <div className="max-h-80 overflow-y-auto">
            <table className="w-full text-sm tabular-nums">
              <thead>
                <tr className="border-b border-ink text-left">
                  <th className="py-2">{unit === "일별" ? "날짜" : "달"}</th>
                  <th className="py-2 text-right">주문</th>
                  <th className="py-2 text-right">순매출</th>
                </tr>
              </thead>
              <tbody>
                {bars.map((bar) => (
                  <tr key={bar.label} className="border-b border-line">
                    <td className="py-2">{bar.label}</td>
                    <td className="py-2 text-right">{bar.orderCount}건</td>
                    <td className="py-2 text-right">{won(bar.netSales)}</td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        </details>
      )}
    </section>
  );
}
