import type { Metadata } from "next";
import Link from "next/link";
import { ProductCatalog } from "@/components/product-catalog";
import { catalogHref, readCatalog } from "@/lib/catalog";
import { getProducts } from "@/lib/server-api";
import { CATEGORIES, SALE_SORTS } from "@/lib/types";

export const metadata: Metadata = { title: "타임세일" };

const PATH = "/sale";

export default async function SalePage({ searchParams }: PageProps<"/sale">) {
  // 검색은 전체 상품 화면에서 하므로 주소에 섞인 검색어는 쓰지 않습니다.
  const catalog = { ...readCatalog(await searchParams, SALE_SORTS), q: "" };
  const { totalItems } = await getProducts({ timeSale: "true", size: "1" });

  return (
    <div className="mx-auto max-w-6xl px-4 pt-12">
      <h1 className="font-display text-4xl font-bold">타임세일</h1>
      {totalItems === 0 ? (
        <div className="py-16">
          <p className="text-lg">지금 진행 중인 타임세일이 없습니다. 세일이 시작되면 여기에 모아 보여 드립니다.</p>
          <Link href="/products" className="btn mt-6">
            전체 상품 보기
          </Link>
        </div>
      ) : (
        <>
          <p className="mt-3 text-muted">정해진 시간에만 이 가격으로 팝니다. 남은 시간이 지나면 평소 가격으로 돌아갑니다.</p>
          <nav aria-label="세일 상품 분류" className="mt-5 flex flex-wrap gap-x-5 text-sm">
            {[undefined, ...CATEGORIES].map((c) => (
              <Link
                key={c?.value ?? "ALL"}
                href={catalogHref(PATH, catalog, { category: c?.value, subCategory: undefined, sizes: [] })}
                aria-current={c?.value === catalog.category ? "true" : undefined}
                className="tab"
              >
                {c?.label ?? "전체"}
              </Link>
            ))}
          </nav>
          <ProductCatalog path={PATH} catalog={catalog} timeSale />
        </>
      )}
    </div>
  );
}
