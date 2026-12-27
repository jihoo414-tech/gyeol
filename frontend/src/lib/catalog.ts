import { CATEGORIES, SORTS, SUB_CATEGORIES, type ProductSort } from "./types";

type RawParams = Record<string, string | string[] | undefined>;

const MAX_PRICE = 100_000_000;
const MAX_CHOICES = 30;

function choices(value: string | string[] | undefined, valid: (v: string) => boolean) {
  return [...new Set([value ?? []].flat())].filter(valid).slice(0, MAX_CHOICES);
}

function price(value: string | string[] | undefined) {
  const text = typeof value === "string" ? value.trim() : "";
  return /^\d{1,9}$/.test(text) ? Math.min(Number(text), MAX_PRICE) : undefined;
}

/** 주소의 검색 조건을 읽습니다. 잘못된 값은 없는 것으로 보고, 순서는 sorts의 첫 번째로 정합니다. */
export function readCatalog(raw: RawParams, sorts: readonly { value: ProductSort }[] = SORTS) {
  let minPrice = price(raw.minPrice);
  let maxPrice = price(raw.maxPrice);
  if (minPrice !== undefined && maxPrice !== undefined && minPrice > maxPrice) {
    [minPrice, maxPrice] = [maxPrice, minPrice];
  }
  const category = CATEGORIES.find((c) => c.value === raw.category)?.value;
  return {
    category,
    subCategory: SUB_CATEGORIES.find((s) => s.value === raw.subCategory && s.category === category)?.value,
    q: typeof raw.q === "string" ? raw.q.trim().slice(0, 50) : "",
    sort: (sorts.find((s) => s.value === raw.sort) ?? sorts[0]).value,
    page: /^\d{1,6}$/.test(String(raw.page)) ? Number(raw.page) : 0,
    brands: choices(raw.brand, (v) => /^\d{1,18}$/.test(v)),
    sizes: choices(raw.size, (v) => v.length > 0 && v.length <= 20),
    minPrice,
    maxPrice,
  };
}

export type Catalog = ReturnType<typeof readCatalog>;

/** 조건이 바뀌면 첫 페이지부터 보도록 page는 따로 넘길 때만 넣습니다. */
export function catalogHref(path: string, catalog: Catalog, changes: Partial<Catalog> = {}) {
  const next = { ...catalog, page: 0, ...changes };
  const params = new URLSearchParams({ sort: next.sort });
  if (next.category) params.set("category", next.category);
  if (next.subCategory) params.set("subCategory", next.subCategory);
  if (next.q) params.set("q", next.q);
  next.brands.forEach((brand) => params.append("brand", brand));
  next.sizes.forEach((size) => params.append("size", size));
  if (next.minPrice !== undefined) params.set("minPrice", String(next.minPrice));
  if (next.maxPrice !== undefined) params.set("maxPrice", String(next.maxPrice));
  if (next.page > 0) params.set("page", String(next.page));
  return `${path}?${params}`;
}

/** 백엔드 상품 목록 API의 이름으로 바꿉니다. */
export function catalogQuery(catalog: Catalog, pageSize: number) {
  const params = new URLSearchParams({ sort: catalog.sort, page: String(catalog.page), size: String(pageSize) });
  if (catalog.category) params.set("category", catalog.category);
  if (catalog.subCategory) params.set("subCategory", catalog.subCategory);
  if (catalog.q) params.set("q", catalog.q);
  catalog.brands.forEach((brand) => params.append("brandId", brand));
  catalog.sizes.forEach((size) => params.append("sizes", size));
  if (catalog.minPrice !== undefined) params.set("minPrice", String(catalog.minPrice));
  if (catalog.maxPrice !== undefined) params.set("maxPrice", String(catalog.maxPrice));
  return params;
}
