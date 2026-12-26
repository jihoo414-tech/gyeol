import type { Metadata } from "next";
import Link from "next/link";
import { ProductGrid } from "@/components/product-card";
import { getRanking } from "@/lib/server-api";
import { CATEGORIES, PERIODS } from "@/lib/types";

export const metadata: Metadata = { title: "랭킹" };

const tab =
  "py-2 text-muted hover:text-cobalt aria-[current]:font-semibold aria-[current]:text-ink";

export default async function RankingsPage({ searchParams }: PageProps<"/rankings">) {
  const raw = await searchParams;
  const period = PERIODS.find((p) => p.value === raw.period) ?? PERIODS[1];
  const category = CATEGORIES.find((c) => c.value === raw.category);
  const ranking = await getRanking({ period: period.value, ...(category && { category: category.value }) });
  const href = (nextPeriod: string, nextCategory?: string) =>
    `/rankings?${new URLSearchParams({ period: nextPeriod, ...(nextCategory && { category: nextCategory }) })}`;

  return (
    <div className="mx-auto max-w-6xl px-4 pt-12">
      <h1 className="font-display text-4xl font-bold">랭킹</h1>
      <p className="mt-3 text-muted">
        최근 {period.label} 동안 많이 팔린 순서입니다. 판매량이 같으면 누적 판매량으로 정합니다.
      </p>
      <div className="mt-6 mb-8 flex flex-wrap items-center justify-between gap-x-6 gap-y-2 border-b border-line pb-3 text-sm">
        <nav aria-label="랭킹 분류" className="flex flex-wrap gap-x-5">
          <Link href={href(period.value)} aria-current={category ? undefined : "true"} className={tab}>
            전체
          </Link>
          {CATEGORIES.map((c) => (
            <Link
              key={c.value}
              href={href(period.value, c.value)}
              aria-current={c === category ? "true" : undefined}
              className={tab}
            >
              {c.label}
            </Link>
          ))}
        </nav>
        <nav aria-label="랭킹 기간" className="flex flex-wrap gap-x-5">
          {PERIODS.map((p) => (
            <Link
              key={p.value}
              href={href(p.value, category?.value)}
              aria-current={p === period ? "true" : undefined}
              className={tab}
            >
              {p.label}
            </Link>
          ))}
        </nav>
      </div>
      <ProductGrid products={ranking.map((r) => r.product)} sold={ranking.map((r) => r.sold)} />
    </div>
  );
}
