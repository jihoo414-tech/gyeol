import Link from "next/link";
import { redirect } from "next/navigation";
import { catalogHref, catalogQuery, type Catalog } from "@/lib/catalog";
import { getFilterOptions, getProducts } from "@/lib/server-api";
import { SALE_SORTS, SORTS, SUB_CATEGORIES } from "@/lib/types";
import { PageLinks } from "./page-links";
import { ProductGrid } from "./product-card";
import { ProductFilter } from "./product-filter";

const PAGE_SIZE = 12;

/** 정렬, 필터, 상품, 페이지 이동. brandId를 넘기면 그 브랜드 상품만, timeSale이면 타임세일 중인 상품만 보여 줍니다. */
export async function ProductCatalog({
  path,
  catalog,
  brandId,
  timeSale = false,
}: {
  path: string;
  catalog: Catalog;
  brandId?: string;
  timeSale?: boolean;
}) {
  const scope: Record<string, string> = {};
  if (catalog.category) scope.category = catalog.category;
  if (catalog.subCategory) scope.subCategory = catalog.subCategory;
  if (catalog.q) scope.q = catalog.q;
  if (brandId) scope.brandId = brandId;
  const query = catalogQuery(brandId ? { ...catalog, brands: [brandId] } : catalog, PAGE_SIZE);
  if (timeSale) {
    scope.timeSale = "true";
    query.set("timeSale", "true");
  }
  const [result, options] = await Promise.all([
    getProducts(query),
    getFilterOptions(scope),
  ]);

  // 상품이 줄어 없어진 페이지로 들어오면 마지막 페이지로 보냅니다.
  if (result.totalPages > 0 && catalog.page >= result.totalPages) {
    redirect(catalogHref(path, catalog, { page: result.totalPages - 1 }));
  }

  // 상품이 없어도 지금 고른 하위 분류는 남겨서 어디에 있는지 보이게 합니다.
  const subCategories = catalog.category
    ? SUB_CATEGORIES.filter((s) => options.subCategories.includes(s.value) || s.value === catalog.subCategory)
    : [];

  return (
    <>
      {subCategories.length > 0 && (
        <nav aria-label="하위 분류" className="mt-5 flex flex-wrap gap-x-5 text-sm">
          <Link
            href={catalogHref(path, catalog, { subCategory: undefined })}
            aria-current={catalog.subCategory ? undefined : "true"}
            className="tab"
          >
            전체
          </Link>
          {subCategories.map((s) => (
            <Link
              key={s.value}
              href={catalogHref(path, catalog, { subCategory: s.value })}
              aria-current={s.value === catalog.subCategory ? "true" : undefined}
              className="tab"
            >
              {s.label}
            </Link>
          ))}
        </nav>
      )}
      <div className="mt-6 flex flex-wrap items-center justify-between gap-x-6 gap-y-2 border-b border-line pb-3 text-sm">
        <p className="text-muted">상품 {result.totalItems}개</p>
        <nav aria-label="정렬" className="flex flex-wrap gap-x-5">
          {(timeSale ? SALE_SORTS : SORTS).map((s) => (
            <Link
              key={s.value}
              href={catalogHref(path, catalog, { sort: s.value })}
              aria-current={s.value === catalog.sort ? "true" : undefined}
              className="tab"
            >
              {s.label}
            </Link>
          ))}
        </nav>
      </div>
      <ProductFilter path={path} catalog={catalog} options={options} showBrands={!brandId} />
      {result.items.length > 0 ? (
        <ProductGrid products={result.items} />
      ) : (
        <div className="py-16">
          <p className="text-lg">
            {timeSale
              ? "지금 이 조건으로 세일 중인 상품이 없습니다. 분류나 필터를 바꿔 보세요."
              : "조건에 맞는 상품이 없습니다. 필터를 줄이거나 다른 검색어로 찾아보세요."}
          </p>
          <Link href={path} className="btn mt-6">
            {timeSale ? "세일 상품 모두 보기" : "전체 상품 보기"}
          </Link>
        </div>
      )}
      <PageLinks page={catalog.page} totalPages={result.totalPages} href={(page) => catalogHref(path, catalog, { page })} />
    </>
  );
}
