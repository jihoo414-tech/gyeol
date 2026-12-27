"use client";

import Link from "next/link";
import { useManageArea } from "@/components/manage-area";
import { LoadState, useMemberData } from "@/components/member-data";
import type { StockGroup, StockReport } from "@/lib/types";

export function StockAlert() {
  const area = useManageArea();
  const { data, error } = useMemberData<StockReport>(`/api${area}/sales/stock`);
  return (
    <section aria-labelledby="stock-alert" className="mt-14">
      <h2 id="stock-alert" className="text-xl font-semibold">
        품절 임박 재고
      </h2>
      {!data ? (
        <LoadState error={error} />
      ) : (
        <>
          <p className="mt-2 text-sm text-muted">
            기간과 관계없이 지금 재고입니다. 판매 중인 상품에서 {data.lowStockLimit}개 이하로 남은 사이즈를 보여 줍니다.
          </p>
          <div className="mt-6 grid gap-x-10 gap-y-8 md:grid-cols-2">
            <StockList title="품절 임박" group={data.low} empty="품절이 임박한 상품이 없습니다." />
            <StockList title="품절" group={data.soldOut} empty="품절된 상품이 없습니다." />
          </div>
        </>
      )}
    </section>
  );
}

function StockList({ title, group, empty }: { title: string; group: StockGroup; empty: string }) {
  const area = useManageArea();
  const hidden = group.total - group.options.length;
  return (
    <div>
      <h3 className="border-b border-ink pb-2 font-semibold">
        {title} {group.total}개
      </h3>
      {group.total === 0 ? (
        <p className="py-6 text-muted">{empty}</p>
      ) : (
        <ul aria-label={title}>
          {group.options.map((option) => (
            <li key={`${option.productId}-${option.size}`} className="border-b border-line">
              <Link
                href={`${area}/products/${option.productId}`}
                className="flex items-center justify-between gap-4 py-3 hover:text-cobalt"
              >
                <span className="min-w-0">
                  <span className="block text-sm text-muted">{option.brand}</span>
                  {option.name} <span className="text-sm text-muted">({option.size})</span>
                </span>
                <span className={`shrink-0 text-sm ${option.stock === 0 ? "text-alert" : "font-semibold"}`}>
                  {option.stock === 0 ? "품절" : `${option.stock}개 남음`}
                </span>
              </Link>
            </li>
          ))}
        </ul>
      )}
      {hidden > 0 && <p className="mt-3 text-sm text-muted">이 밖에 {hidden}개가 더 있습니다.</p>}
    </div>
  );
}
