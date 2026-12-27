import type { Metadata } from "next";
import { ManageAreaProvider } from "@/components/manage-area";

export const metadata: Metadata = { title: "브랜드 관리" };

export default function PartnerLayout({ children }: LayoutProps<"/partner">) {
  return (
    <div className="mx-auto max-w-5xl px-4 pt-12">
      <ManageAreaProvider area="/partner">{children}</ManageAreaProvider>
    </div>
  );
}
