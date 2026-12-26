"use client";

import Link from "next/link";
import { useState, type FormEvent } from "react";
import { GarmentTile } from "@/components/garment";
import { LoadState, useMemberData } from "@/components/member-data";
import { Pager } from "@/components/pager";
import { SUB_CATEGORIES, orderDate, won, type AdminProduct, type Page } from "@/lib/types";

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
                  imageId={product.imageId}
                  sizes="64px"
                  className="h-20 w-16 shrink-0"
                />
                <span className="min-w-0 flex-1">
                  <span className="block text-sm text-muted">
                    {product.brand} · {SUB_CATEGORIES.find((s) => s.value === product.subCategory)?.label}
                  </span>
                  {product.name}
                  <span className="block text-sm text-muted">{won(product.salePrice)}</span>
                  {product.release && (
                    <span className="block text-sm text-cobalt">
                      한정 발매 {orderDate(product.release.opensAt)}, 1인 {product.release.limitPerMember}개
                    </span>
                  )}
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
      {data && <Pager label="상품 페이지" page={page} totalPages={data.totalPages} onChange={setPage} />}
    </>
  );
}
