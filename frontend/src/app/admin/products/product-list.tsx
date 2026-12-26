"use client";

import Link from "next/link";
import { useState, type FormEvent } from "react";
import { GarmentTile } from "@/components/garment";
import { LoadState, useMemberData } from "@/components/member-data";
import { won, type AdminProduct, type Page } from "@/lib/types";

export function AdminProductList() {
  const [q, setQ] = useState("");
  const [page, setPage] = useState(0);
  const { data, error } = useMemberData<Page<AdminProduct>>(
    `/api/admin/products?${new URLSearchParams({ q, page: String(page) })}`,
  );

  function search(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    setQ(String(new FormData(event.currentTarget).get("q")).trim());
    setPage(0);
  }

  return (
    <>
      <div className="flex flex-wrap items-center justify-between gap-4">
        <h1 className="font-display text-4xl font-bold">상품 관리</h1>
        <Link href="/admin/products/new" className="btn">
          상품 등록
        </Link>
      </div>
      <form onSubmit={search} role="search" className="mt-6 flex max-w-md items-end gap-2">
        <label className="flex-1">
          <span className="sr-only">관리 상품 검색</span>
          <input name="q" type="search" maxLength={50} placeholder="상품, 브랜드 검색" className="field" />
        </label>
        <button className="btn">찾기</button>
      </form>
      {error && data && (
        <p role="alert" className="mt-4 text-alert">
          {error}
        </p>
      )}
      {!data ? (
        <LoadState error={error} />
      ) : data.items.length === 0 ? (
        <p className="py-10 text-muted">조건에 맞는 상품이 없습니다.</p>
      ) : (
        <ul className="mt-6 border-t border-ink">
          {data.items.map(({ product, onSale, totalStock }) => (
            <li key={product.id} className="border-b border-line">
              <Link href={`/admin/products/${product.id}`} className="flex items-center gap-4 py-3 hover:text-cobalt">
                <GarmentTile
                  category={product.category}
                  color={product.colorHex}
                  seed={product.id}
                  className="h-20 w-16 shrink-0"
                />
                <span className="min-w-0 flex-1">
                  <span className="block text-sm text-muted">{product.brand}</span>
                  {product.name}
                  <span className="block text-sm text-muted">{won(product.salePrice)}</span>
                </span>
                <span className="shrink-0 text-right text-sm">
                  <span className={`block ${onSale ? "" : "text-alert"}`}>{onSale ? "판매 중" : "판매 중지"}</span>
                  <span className={totalStock === 0 ? "text-alert" : "text-muted"}>재고 {totalStock}개</span>
                </span>
              </Link>
            </li>
          ))}
        </ul>
      )}
      {data && data.totalPages > 1 && (
        <nav aria-label="상품 페이지" className="mt-6 flex items-center justify-center gap-4">
          <button
            type="button"
            className="min-h-11 cursor-pointer px-3 hover:text-cobalt disabled:cursor-not-allowed disabled:text-line"
            disabled={page === 0}
            onClick={() => setPage(page - 1)}
          >
            이전
          </button>
          <span className="tabular-nums">
            {page + 1} / {data.totalPages}
          </span>
          <button
            type="button"
            className="min-h-11 cursor-pointer px-3 hover:text-cobalt disabled:cursor-not-allowed disabled:text-line"
            disabled={page + 1 >= data.totalPages}
            onClick={() => setPage(page + 1)}
          >
            다음
          </button>
        </nav>
      )}
    </>
  );
}
