"use client";

import Link from "next/link";
import { useState, type FormEvent } from "react";
import { ErrorText } from "@/components/error-text";
import { FilterButtons } from "@/components/filter-buttons";
import { GarmentTile } from "@/components/garment";
import { useManageArea } from "@/components/manage-area";
import { LoadState, useMemberData } from "@/components/member-data";
import { Pager } from "@/components/pager";
import { koreanDateTime, won } from "@/lib/format";
import { PRODUCT_APPROVAL, SUB_CATEGORIES, timeSaleStatus, type AdminProduct, type Page, type ProductApproval } from "@/lib/types";

const APPROVAL_FILTERS: { value: ProductApproval | ""; label: string }[] = [
  { value: "", label: "전체" },
  ...(Object.keys(PRODUCT_APPROVAL) as ProductApproval[]).map((value) => ({ value, label: PRODUCT_APPROVAL[value] })),
];

export function AdminProductList() {
  const area = useManageArea();
  const [q, setQ] = useState("");
  const [approval, setApproval] = useState<ProductApproval | "">("");
  const [page, setPage] = useState(0);
  const params = new URLSearchParams({ q, page: String(page), ...(approval && { approval }) });
  const { data, error } = useMemberData<Page<AdminProduct>>(`/api${area}/products?${params}`);

  function search(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    setQ(String(new FormData(event.currentTarget).get("q")).trim());
    setPage(0);
  }

  return (
    <>
      <div className="flex flex-wrap items-center justify-between gap-4">
        <h1 className="font-display text-4xl font-bold">상품 관리</h1>
        <Link href={`${area}/products/new`} className="btn">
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
      <FilterButtons
        label="승인 상태"
        items={APPROVAL_FILTERS}
        value={approval}
        onChange={(next) => {
          setApproval(next);
          setPage(0);
        }}
      />
      {data && <ErrorText className="mt-4">{error}</ErrorText>}
      {!data ? (
        <LoadState error={error} />
      ) : data.items.length === 0 ? (
        <p className="py-10 text-muted">조건에 맞는 상품이 없습니다.</p>
      ) : (
        <ul className="mt-2 border-t border-ink">
          {data.items.map(({ product, onSale, approval, totalStock, timeSale }) => (
            <li key={product.id} className="border-b border-line">
              <Link href={`${area}/products/${product.id}`} className="flex items-center gap-4 py-3 hover:text-cobalt">
                <GarmentTile product={product} sizes="64px" className="h-20 w-16 shrink-0" />
                <span className="min-w-0 flex-1">
                  <span className="block text-sm text-muted">
                    {product.brand} · {SUB_CATEGORIES.find((s) => s.value === product.subCategory)?.label}
                  </span>
                  {product.name}
                  <span className="block text-sm text-muted">{won(product.salePrice)}</span>
                  {timeSale && !timeSale.ended && (
                    <span className="block text-sm text-alert">
                      타임세일 {timeSaleStatus(timeSale)} {timeSale.discountRate}%, {koreanDateTime(timeSale.startsAt)} ~{" "}
                      {koreanDateTime(timeSale.endsAt)}
                    </span>
                  )}
                  {product.release && (
                    <span className="block text-sm text-cobalt">
                      한정 발매 {koreanDateTime(product.release.opensAt)}, 1인 {product.release.limitPerMember}개
                    </span>
                  )}
                </span>
                <span className="shrink-0 text-right text-sm">
                  <span className={`block ${onSale ? "" : "text-alert"}`}>
                    {approval !== "APPROVED" ? PRODUCT_APPROVAL[approval] : onSale ? "판매 중" : "판매 중지"}
                  </span>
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
