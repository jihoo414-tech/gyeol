import type { Metadata } from "next";
import Link from "next/link";
import { getBrands } from "@/lib/server-api";

export const metadata: Metadata = { title: "브랜드" };

export default async function BrandsPage() {
  const brands = await getBrands();

  return (
    <div className="mx-auto max-w-6xl px-4 pt-12">
      <h1 className="font-display text-4xl font-bold">브랜드</h1>
      <p className="mt-3 text-muted">지금 판매 중인 브랜드 {brands.length}곳입니다.</p>
      <ul className="mt-8 grid border-t border-line md:grid-cols-2 md:gap-x-12">
        {brands.map((brand) => (
          <li key={brand.id} className="border-b border-line">
            <Link
              href={`/brands/${brand.id}`}
              className="flex min-h-20 items-center justify-between gap-4 py-4 hover:text-cobalt"
            >
              <span className="min-w-0 font-display text-2xl font-bold break-words">{brand.name}</span>
              <span className="shrink-0 text-sm text-muted">상품 {brand.productCount}개</span>
            </Link>
          </li>
        ))}
      </ul>
    </div>
  );
}
