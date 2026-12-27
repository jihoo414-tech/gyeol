import type { Metadata } from "next";
import Link from "next/link";
import { AdminGate } from "./admin-gate";

export const metadata: Metadata = { title: "관리" };

const MENU = [
  { href: "/admin/sales", label: "매출" },
  { href: "/admin/settlements", label: "정산" },
  { href: "/admin/products", label: "상품" },
  { href: "/admin/brands", label: "브랜드" },
  { href: "/admin/orders", label: "주문" },
  { href: "/admin/returns", label: "반품·교환" },
  { href: "/admin/refunds", label: "환불" },
  { href: "/admin/coupons", label: "쿠폰" },
  { href: "/admin/questions", label: "문의" },
  { href: "/admin/snaps", label: "스냅" },
  { href: "/admin/mails", label: "메일" },
] as const;

export default function AdminLayout({ children }: LayoutProps<"/admin">) {
  return (
    <div className="mx-auto max-w-5xl px-4 pt-12">
      <nav aria-label="관리 메뉴" className="mb-8 flex flex-wrap gap-x-6 border-b border-line pb-3">
        {MENU.map(({ href, label }) => (
          <Link key={href} href={href} className="py-2 hover:text-cobalt">
            {label}
          </Link>
        ))}
      </nav>
      <AdminGate>{children}</AdminGate>
    </div>
  );
}
