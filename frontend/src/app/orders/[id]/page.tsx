import type { Metadata } from "next";
import { notFound } from "next/navigation";
import { OrderDetail } from "./order-detail";

export const metadata: Metadata = { title: "주문 상세" };

export default async function OrderPage({ params }: PageProps<"/orders/[id]">) {
  const { id } = await params;
  if (!/^\d{1,18}$/.test(id)) notFound();
  return (
    <div className="mx-auto max-w-3xl px-4 pt-12">
      <OrderDetail id={id} />
    </div>
  );
}
