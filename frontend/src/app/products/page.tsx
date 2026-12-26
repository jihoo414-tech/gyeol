import type { Metadata } from "next";
import { ProductCatalog } from "@/components/product-catalog";
import { readCatalog } from "@/lib/catalog";
import { CATEGORIES, SUB_CATEGORIES } from "@/lib/types";

export const metadata: Metadata = { title: "상품" };

export default async function ProductsPage({ searchParams }: PageProps<"/products">) {
  const catalog = readCatalog(await searchParams);
  const category =
    SUB_CATEGORIES.find((s) => s.value === catalog.subCategory) ??
    CATEGORIES.find((c) => c.value === catalog.category);

  return (
    <div className="mx-auto max-w-6xl px-4 pt-12">
      <h1 className="font-display text-4xl font-bold">
        {catalog.q ? `‘${catalog.q}’ 검색 결과` : (category?.label ?? "전체 상품")}
      </h1>
      <ProductCatalog path="/products" catalog={catalog} />
    </div>
  );
}
