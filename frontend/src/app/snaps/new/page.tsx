import type { Metadata } from "next";
import { getProduct } from "@/lib/server-api";
import { SnapForm } from "./snap-form";

export const metadata: Metadata = { title: "스냅 올리기" };

export default async function NewSnapPage({ searchParams }: PageProps<"/snaps/new">) {
  const { productId } = await searchParams;
  // 상품 화면에서 왔으면 그 상품을 미리 골라 둡니다.
  const detail = typeof productId === "string" && /^\d{1,18}$/.test(productId) ? await getProduct(productId) : null;

  return (
    <div className="mx-auto max-w-3xl px-4 pt-12">
      <h1 className="font-display text-4xl font-bold">스냅 올리기</h1>
      <SnapForm key={detail?.product.id} initialProduct={detail?.product} />
    </div>
  );
}
