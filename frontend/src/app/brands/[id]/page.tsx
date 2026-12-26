import type { Metadata } from "next";
import Link from "next/link";
import { notFound } from "next/navigation";
import { ProductCatalog } from "@/components/product-catalog";
import { catalogHref, readCatalog } from "@/lib/catalog";
import { getBrand } from "@/lib/server-api";
import { CATEGORIES } from "@/lib/types";

export async function generateMetadata({ params }: PageProps<"/brands/[id]">): Promise<Metadata> {
  const brand = await getBrand((await params).id);
  return { title: brand?.name ?? "브랜드" };
}

export default async function BrandPage({ params, searchParams }: PageProps<"/brands/[id]">) {
  const { id } = await params;
  const brand = await getBrand(id);
  if (!brand) notFound();
  const path = `/brands/${brand.id}`;
  // 브랜드는 주소로 정해지므로 검색 조건에 섞인 브랜드와 검색어는 쓰지 않습니다.
  const catalog = { ...readCatalog(await searchParams), brands: [], q: "" };

  return (
    <div className="mx-auto max-w-6xl px-4 pt-12">
      <Link href="/brands" className="text-sm text-muted underline underline-offset-4 hover:text-cobalt">
        브랜드
      </Link>
      <h1 className="mt-3 font-display text-4xl font-bold">{brand.name}</h1>
      <nav aria-label="브랜드 상품 분류" className="mt-5 flex flex-wrap gap-x-5 text-sm">
        <Link
          href={catalogHref(path, catalog, { category: undefined, subCategory: undefined, sizes: [] })}
          aria-current={catalog.category ? undefined : "true"}
          className="tab"
        >
          전체
        </Link>
        {CATEGORIES.filter((c) => brand.categories.includes(c.value)).map((c) => (
          <Link
            key={c.value}
            href={catalogHref(path, catalog, { category: c.value, subCategory: undefined, sizes: [] })}
            aria-current={c.value === catalog.category ? "true" : undefined}
            className="tab"
          >
            {c.label}
          </Link>
        ))}
      </nav>
      <ProductCatalog path={path} catalog={catalog} brandId={String(brand.id)} />
    </div>
  );
}
