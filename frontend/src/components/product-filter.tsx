import Form from "next/form";
import Link from "next/link";
import { catalogHref, type Catalog } from "@/lib/catalog";
import { won } from "@/lib/format";
import type { FilterOptions } from "@/lib/types";

const legend = "mb-3 text-sm font-semibold";
const choice =
  "inline-flex min-h-11 cursor-pointer items-center border border-line bg-white px-4 text-sm hover:border-ink has-checked:border-ink has-checked:bg-ink has-checked:text-white has-focus-visible:outline-2 has-focus-visible:outline-offset-2 has-focus-visible:outline-cobalt";

function priceLabel({ minPrice, maxPrice }: Catalog) {
  if (minPrice !== undefined && maxPrice !== undefined) return `${won(minPrice)} ~ ${won(maxPrice)}`;
  return minPrice !== undefined ? `${won(minPrice)} 이상` : `${won(maxPrice ?? 0)} 이하`;
}

function Choices({
  title,
  name,
  items,
  selected,
}: {
  title: string;
  name: string;
  items: { value: string; label: string }[];
  selected: string[];
}) {
  return (
    <fieldset>
      <legend className={legend}>{title}</legend>
      <div className="flex flex-wrap gap-2">
        {items.map(({ value, label }) => (
          <label key={value} className={choice}>
            <input
              type="checkbox"
              name={name}
              value={value}
              defaultChecked={selected.includes(value)}
              className="sr-only"
            />
            {label}
          </label>
        ))}
      </div>
    </fieldset>
  );
}

/** showBrands가 false면 브랜드를 고르는 칸을 뺍니다(브랜드 화면). */
export function ProductFilter({
  path,
  catalog,
  options,
  showBrands,
}: {
  path: string;
  catalog: Catalog;
  options: FilterOptions;
  showBrands: boolean;
}) {
  const { brands, sizes, minPrice, maxPrice } = catalog;
  // 분류를 옮겨 목록에서 사라진 항목도 고른 상태로 보여 줘야 해제할 수 있습니다.
  const brandName = (id: string) => options.brands.find((b) => String(b.id) === id)?.name ?? "다른 브랜드";
  const brandItems = [
    ...options.brands.map((b) => ({ value: String(b.id), label: b.name })),
    ...brands
      .filter((id) => !options.brands.some((b) => String(b.id) === id))
      .map((id) => ({ value: id, label: brandName(id) })),
  ];
  const sizeItems = [...new Set([...options.sizes, ...sizes])].map((size) => ({ value: size, label: size }));

  const chips = [
    ...brands.map((id) => ({
      key: `brand-${id}`,
      label: brandName(id),
      href: catalogHref(path, catalog, { brands: brands.filter((b) => b !== id) }),
    })),
    ...sizes.map((size) => ({
      key: `size-${size}`,
      label: `사이즈 ${size}`,
      href: catalogHref(path, catalog, { sizes: sizes.filter((s) => s !== size) }),
    })),
    ...(minPrice !== undefined || maxPrice !== undefined
      ? [
          {
            key: "price",
            label: priceLabel(catalog),
            href: catalogHref(path, catalog, { minPrice: undefined, maxPrice: undefined }),
          },
        ]
      : []),
  ];
  const cleared = catalogHref(path, catalog, {
    brands: [],
    sizes: [],
    minPrice: undefined,
    maxPrice: undefined,
  });

  return (
    <div className="mb-10">
      {/* 조건이 바뀌면 새로 그려서 체크 표시와 가격 칸을 주소와 맞춥니다. */}
      <details key={catalogHref(path, catalog)} className="group border-b border-line">
        <summary className="flex min-h-12 cursor-pointer list-none items-center justify-between font-semibold hover:text-cobalt [&::-webkit-details-marker]:hidden">
          <span>필터{chips.length > 0 && ` ${chips.length}`}</span>
          <span aria-hidden className="text-xl font-normal group-open:rotate-45">
            +
          </span>
        </summary>
        <Form action={path} className="grid gap-8 pt-4 pb-8 md:grid-cols-2">
          <input type="hidden" name="sort" value={catalog.sort} />
          {catalog.category && <input type="hidden" name="category" value={catalog.category} />}
          {catalog.subCategory && <input type="hidden" name="subCategory" value={catalog.subCategory} />}
          {catalog.q && <input type="hidden" name="q" value={catalog.q} />}
          {showBrands && brandItems.length > 0 && (
            <Choices title="브랜드" name="brand" items={brandItems} selected={brands} />
          )}
          {sizeItems.length > 0 && <Choices title="사이즈" name="size" items={sizeItems} selected={sizes} />}
          <fieldset>
            <legend className={legend}>가격</legend>
            <div className="flex max-w-md items-center gap-3">
              <input
                name="minPrice"
                type="number"
                min={0}
                inputMode="numeric"
                aria-label="최저 가격(원)"
                placeholder={options.minPrice === null ? "0" : String(options.minPrice)}
                defaultValue={minPrice}
                className="h-11 w-full min-w-0 border border-line bg-white px-3"
              />
              <span aria-hidden>~</span>
              <input
                name="maxPrice"
                type="number"
                min={0}
                inputMode="numeric"
                aria-label="최고 가격(원)"
                placeholder={options.maxPrice === null ? "" : String(options.maxPrice)}
                defaultValue={maxPrice}
                className="h-11 w-full min-w-0 border border-line bg-white px-3"
              />
              <span className="shrink-0 text-sm">원</span>
            </div>
          </fieldset>
          <div className="flex items-end md:justify-end">
            <button className="btn w-full md:w-auto">필터 적용하기</button>
          </div>
        </Form>
      </details>
      {chips.length > 0 && (
        <ul aria-label="고른 필터" className="mt-4 flex flex-wrap items-center gap-2 text-sm">
          {chips.map((chip) => (
            <li key={chip.key}>
              <Link
                href={chip.href}
                aria-label={`${chip.label} 해제`}
                className="inline-flex min-h-11 items-center gap-2 border border-ink px-3 hover:border-cobalt hover:text-cobalt"
              >
                {chip.label}
                <span aria-hidden>×</span>
              </Link>
            </li>
          ))}
          <li>
            <Link href={cleared} className="inline-flex min-h-11 items-center px-2 underline underline-offset-4 hover:text-cobalt">
              모두 해제
            </Link>
          </li>
        </ul>
      )}
    </div>
  );
}
