import Link from "next/link";
import { PartnerGate } from "./partner-gate";

const MENU = [
  { href: "/partner/sales", label: "매출" },
  { href: "/partner/settlements", label: "정산" },
  { href: "/partner/products", label: "상품" },
  { href: "/partner/orders", label: "주문" },
  { href: "/partner/returns", label: "반품·교환" },
  { href: "/partner/questions", label: "문의" },
] as const;

export default function PartnerManageLayout({ children }: LayoutProps<"/partner">) {
  return (
    <PartnerGate
      menu={
        <nav aria-label="브랜드 관리 메뉴" className="mb-8 flex flex-wrap gap-x-6 border-b border-line pb-3">
          {MENU.map(({ href, label }) => (
            <Link key={href} href={href} className="py-2 hover:text-cobalt">
              {label}
            </Link>
          ))}
        </nav>
      }
    >
      {children}
    </PartnerGate>
  );
}
