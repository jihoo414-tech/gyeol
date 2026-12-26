"use client";

import Link from "next/link";
import { LoadState, useMemberData } from "@/components/member-data";
import { ProductGrid } from "@/components/product-card";
import type { Product } from "@/lib/types";

/** 찜을 풀어도 목록에서 바로 빼지 않습니다. 잘못 눌렀을 때 다시 찜할 수 있습니다. */
export function WishList() {
  const { data: products, error } = useMemberData<Product[]>("/api/wishes");
  if (!products) return <LoadState error={error} />;
  if (products.length === 0) {
    return (
      <div className="py-8">
        <p className="text-lg">아직 찜한 상품이 없습니다.</p>
        <Link href="/products" className="btn mt-6">
          상품 보러 가기
        </Link>
      </div>
    );
  }
  return <ProductGrid products={products} />;
}
