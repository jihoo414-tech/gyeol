import type { Metadata } from "next";
import Link from "next/link";
import { AdminGate } from "./admin-gate";

export const metadata: Metadata = { title: "관리" };

export default function AdminLayout({ children }: LayoutProps<"/admin">) {
  return (
    <div className="mx-auto max-w-5xl px-4 pt-12">
      <nav aria-label="관리 메뉴" className="mb-8 flex flex-wrap gap-x-6 border-b border-line pb-3">
        <Link href="/admin/sales" className="py-2 hover:text-cobalt">
          매출
        </Link>
        <Link href="/admin/products" className="py-2 hover:text-cobalt">
          상품
        </Link>
        <Link href="/admin/orders" className="py-2 hover:text-cobalt">
          주문
        </Link>
        <Link href="/admin/returns" className="py-2 hover:text-cobalt">
          반품·교환
        </Link>
        <Link href="/admin/coupons" className="py-2 hover:text-cobalt">
          쿠폰
        </Link>
        <Link href="/admin/questions" className="py-2 hover:text-cobalt">
          문의
        </Link>
      </nav>
      <AdminGate>{children}</AdminGate>
    </div>
  );
}
