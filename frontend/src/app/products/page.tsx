import type { Metadata } from "next";
import Link from "next/link";
import { ProductGrid } from "@/components/product-card";
import { getProducts } from "@/lib/server-api";
import { CATEGORIES, SORTS } from "@/lib/types";

export const metadata: Metadata = { title: "상품" };

const PAGE_SIZE = "12";

export default async function ProductsPage({ searchParams }: PageProps<"/products">) {
  const raw = await searchParams;
  const category = CATEGORIES.find((c) => c.value === raw.category);
  const sort = SORTS.find((s) => s.value === raw.sort) ?? SORTS[0];
  const q = typeof raw.q === "string" ? raw.q.trim().slice(0, 50) : "";
  const page = /^\d{1,6}$/.test(String(raw.page)) ? Number(raw.page) : 0;

  const filters: Record<string, string> = { sort: sort.value };
  if (category) filters.category = category.value;
  if (q) filters.q = q;
  const result = await getProducts({ ...filters, page: String(page), size: PAGE_SIZE });
  const href = (changes: Record<string, string>) => `/products?${new URLSearchParams({ ...filters, ...changes })}`;

  return (
    <div className="mx-auto max-w-6xl px-4 pt-12">
      <h1 className="font-display text-4xl font-bold">
        {q ? `‘${q}’ 검색 결과` : (category?.label ?? "전체 상품")}
      </h1>
      <div className="mt-6 mb-8 flex flex-wrap items-center justify-between gap-x-6 gap-y-2 border-b border-line pb-3 text-sm">
        <p className="text-muted">상품 {result.totalItems}개</p>
        <nav aria-label="정렬" className="flex flex-wrap gap-x-5">
          {SORTS.map((s) => (
            <Link
              key={s.value}
              href={href({ sort: s.value })}
              aria-current={s.value === sort.value ? "true" : undefined}
              className="py-2 text-muted hover:text-cobalt aria-[current]:font-semibold aria-[current]:text-ink"
            >
              {s.label}
            </Link>
          ))}
        </nav>
      </div>
      {result.items.length > 0 ? (
        <ProductGrid products={result.items} />
      ) : (
        <div className="py-16">
          <p className="text-lg">조건에 맞는 상품이 없습니다. 다른 검색어로 찾아보세요.</p>
          <Link href="/products" className="btn mt-6">
            전체 상품 보기
          </Link>
        </div>
      )}
      {result.totalPages > 1 && (
        <nav aria-label="페이지" className="mt-14 flex justify-center gap-2">
          {Array.from({ length: result.totalPages }, (_, i) => (
            <Link
              key={i}
              href={href({ page: String(i) })}
              aria-label={`${i + 1}페이지`}
              aria-current={i === page ? "page" : undefined}
              className="grid size-11 place-items-center hover:text-cobalt aria-[current]:bg-ink aria-[current]:text-white"
            >
              {i + 1}
            </Link>
          ))}
        </nav>
      )}
    </div>
  );
}
