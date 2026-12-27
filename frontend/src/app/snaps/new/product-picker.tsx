"use client";

import { useState } from "react";
import { ErrorText } from "@/components/error-text";
import { GarmentTile } from "@/components/garment";
import { useAction } from "@/components/use-action";
import { api } from "@/lib/client-api";
import type { Page, Product } from "@/lib/types";

const MAX_PRODUCTS = 10;

/** 이름으로 상품을 찾아 고릅니다. 스냅 양식 안에 있으므로 form을 따로 만들지 않습니다. */
export function ProductPicker({ products, onChange }: { products: Product[]; onChange: (products: Product[]) => void }) {
  const [query, setQuery] = useState("");
  const [found, setFound] = useState<Product[] | null>(null);
  const { busy, error, run } = useAction();
  const full = products.length >= MAX_PRODUCTS;

  function search() {
    const q = query.trim();
    if (q === "") return;
    void run(async () => {
      setFound((await api<Page<Product>>(`/api/products?${new URLSearchParams({ q, size: "8" })}`)).items);
    });
  }

  return (
    <fieldset className="min-w-0">
      <legend className="font-semibold">
        사진 속 상품 ({products.length}/{MAX_PRODUCTS})
      </legend>
      {products.length > 0 && (
        <ul aria-label="고른 상품" className="mt-2 border-t border-line">
          {products.map((product) => (
            <Row
              key={product.id}
              product={product}
              action="빼기"
              onClick={() => onChange(products.filter((p) => p.id !== product.id))}
            />
          ))}
        </ul>
      )}
      <div className="mt-3 flex gap-2">
        <input
          type="search"
          aria-label="연결할 상품 찾기"
          placeholder="상품이나 브랜드 이름"
          value={query}
          onChange={(event) => setQuery(event.currentTarget.value)}
          onKeyDown={(event) => {
            // 한글을 조합하는 중의 Enter는 글자를 확정하는 것이라 찾지 않습니다.
            if (event.key !== "Enter" || event.nativeEvent.isComposing) return;
            event.preventDefault();
            search();
          }}
          className="h-12 min-w-0 flex-1 border border-line bg-white px-3 text-base"
        />
        <button type="button" className="btn" disabled={busy} onClick={search}>
          찾기
        </button>
      </div>
      <ErrorText className="mt-3">{error}</ErrorText>
      {full && <p className="mt-3 text-sm text-muted">상품은 {MAX_PRODUCTS}개까지 연결할 수 있습니다.</p>}
      {found?.length === 0 && (
        <p role="status" className="mt-3 text-muted">
          맞는 상품이 없습니다. 다른 이름으로 찾아보세요.
        </p>
      )}
      {found && found.length > 0 && (
        <ul aria-label="찾은 상품" className="mt-3 bg-white px-4">
          {found.map((product) => (
            <Row
              key={product.id}
              product={product}
              action={products.some((p) => p.id === product.id) ? "고름" : "고르기"}
              disabled={full || products.some((p) => p.id === product.id)}
              onClick={() => onChange([...products, product])}
            />
          ))}
        </ul>
      )}
    </fieldset>
  );
}

function Row({
  product,
  action,
  disabled,
  onClick,
}: {
  product: Product;
  action: string;
  disabled?: boolean;
  onClick: () => void;
}) {
  return (
    <li className="flex items-center gap-3 border-b border-line py-2 last:border-b-0">
      <GarmentTile product={product} sizes="48px" className="h-14 w-12 shrink-0" />
      <p className="min-w-0 flex-1 wrap-anywhere">
        <span className="block text-sm text-muted">{product.brand}</span>
        {product.name}
      </p>
      <button
        type="button"
        aria-label={`${product.name} ${action}`}
        disabled={disabled}
        onClick={onClick}
        className="text-btn shrink-0 px-2 hover:text-cobalt disabled:cursor-not-allowed disabled:text-muted disabled:no-underline"
      >
        {action}
      </button>
    </li>
  );
}
