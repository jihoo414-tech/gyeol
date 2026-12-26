import type { Metadata } from "next";
import { RecentList } from "@/components/recent-products";

export const metadata: Metadata = { title: "최근 본 상품" };

export default function RecentPage() {
  return (
    <div className="mx-auto max-w-6xl px-4 pt-12">
      <h1 className="mb-8 font-display text-4xl font-bold">최근 본 상품</h1>
      <RecentList />
    </div>
  );
}
