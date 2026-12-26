import type { Metadata } from "next";
import Link from "next/link";
import { SnapList } from "./snap-list";

export const metadata: Metadata = { title: "스냅" };

export default async function SnapsPage({ searchParams }: PageProps<"/snaps">) {
  const { productId: raw } = await searchParams;
  const productId = typeof raw === "string" && /^\d{1,18}$/.test(raw) ? raw : undefined;

  return (
    <div className="mx-auto max-w-6xl px-4 pt-12">
      <div className="flex flex-wrap items-center justify-between gap-4">
        <h1 className="font-display text-4xl font-bold">{productId ? "이 상품의 스냅" : "스냅"}</h1>
        <div className="flex items-center gap-6">
          <Link href="/snaps/mine" className="py-3 text-sm underline underline-offset-4 hover:text-cobalt">
            내 스냅
          </Link>
          <Link href={`/snaps/new${productId ? `?productId=${productId}` : ""}`} className="btn">
            스냅 올리기
          </Link>
        </div>
      </div>
      {productId ? (
        <p className="mt-3 flex gap-4 text-sm">
          <Link href={`/products/${productId}`} className="py-2 underline underline-offset-4 hover:text-cobalt">
            상품 보기
          </Link>
          <Link href="/snaps" className="py-2 underline underline-offset-4 hover:text-cobalt">
            전체 스냅 보기
          </Link>
        </p>
      ) : (
        <p className="mt-3 text-muted">사진을 누르면 입은 상품을 바로 볼 수 있습니다.</p>
      )}
      <SnapList key={productId} productId={productId} />
    </div>
  );
}
