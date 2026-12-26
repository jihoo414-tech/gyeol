"use client";

import Link from "next/link";
import { useEffect, useState } from "react";
import { api, errorMessage } from "@/lib/client-api";
import { addRecent, clearRecent, useRecentIds } from "@/lib/recent";
import type { Product } from "@/lib/types";
import { LoadState } from "./member-data";
import { ProductGrid } from "./product-card";

/** 상품 상세 화면에 두면 그 상품을 본 기록에 남깁니다. */
export function RecordView({ productId }: { productId: number }) {
  useEffect(() => addRecent(productId), [productId]);
  return null;
}

function useRecentProducts(limit?: number) {
  const ids = useRecentIds();
  const query = ids?.slice(0, limit).join(",");
  const [result, setResult] = useState<{ query: string; products?: Product[]; error?: string }>();

  useEffect(() => {
    if (!query) return;
    let stale = false;
    api<Product[]>(`/api/products/recent?ids=${query}`).then(
      (products) => !stale && setResult({ query, products }),
      (e) => !stale && setResult({ query, error: errorMessage(e) }),
    );
    return () => {
      stale = true;
    };
  }, [query]);

  if (query === "") return { products: [], error: "" };
  // 새 목록을 불러오는 동안에는 이전 목록을 그대로 보여 줍니다.
  return { products: result?.products, error: result?.error ?? "" };
}

export function RecentList() {
  const { products, error } = useRecentProducts();
  if (!products) return <LoadState error={error} />;
  if (products.length === 0) {
    return (
      <div className="py-8">
        <p className="text-lg">아직 본 상품이 없습니다.</p>
        <Link href="/products" className="btn mt-6">
          상품 보러 가기
        </Link>
      </div>
    );
  }
  return (
    <>
      <div className="mb-6 flex flex-wrap items-center justify-between gap-x-4">
        <p className="text-sm text-muted">이 브라우저에서 본 상품을 20개까지 보여 줍니다. 로그아웃하면 지워집니다.</p>
        <button
          type="button"
          onClick={clearRecent}
          className="min-h-11 cursor-pointer text-sm underline underline-offset-4 hover:text-cobalt"
        >
          모두 지우기
        </button>
      </div>
      <ProductGrid products={products} />
    </>
  );
}

/** 홈 화면용. 본 상품이 없거나 불러오지 못하면 자리를 차지하지 않습니다. */
export function RecentShelf() {
  const { products } = useRecentProducts(4);
  if (!products?.length) return null;
  return (
    <section aria-labelledby="recent-title" className="pt-20">
      <div className="mb-6 flex items-baseline justify-between">
        <h2 id="recent-title" className="font-display text-2xl font-bold">
          최근 본 상품
        </h2>
        <Link href="/recent" className="text-sm underline underline-offset-4 hover:text-cobalt">
          모두 보기
        </Link>
      </div>
      <ProductGrid products={products} />
    </section>
  );
}
