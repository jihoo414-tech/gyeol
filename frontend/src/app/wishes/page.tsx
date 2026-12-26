import type { Metadata } from "next";
import { WishList } from "./wish-list";

export const metadata: Metadata = { title: "찜한 상품" };

export default function WishesPage() {
  return (
    <div className="mx-auto max-w-6xl px-4 pt-12">
      <h1 className="mb-8 font-display text-4xl font-bold">찜한 상품</h1>
      <WishList />
    </div>
  );
}
