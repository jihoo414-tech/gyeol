import type { Metadata } from "next";
import { CartView } from "./cart-view";

export const metadata: Metadata = { title: "장바구니" };

export default function CartPage() {
  return (
    <div className="mx-auto max-w-6xl px-4 pt-12">
      <h1 className="font-display text-4xl font-bold">장바구니</h1>
      <CartView />
    </div>
  );
}
