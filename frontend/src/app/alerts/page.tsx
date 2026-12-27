import type { Metadata } from "next";
import { EmailVerification } from "@/components/email-verification";
import { PriceList } from "./price-list";
import { RestockList } from "./restock-list";

export const metadata: Metadata = { title: "알림" };

export default function AlertsPage() {
  return (
    <div className="mx-auto max-w-3xl px-4 pt-12">
      <h1 className="font-display text-4xl font-bold">알림</h1>
      <EmailVerification />
      <section className="mt-10">
        <h2 className="font-display text-2xl font-bold">희망 가격</h2>
        <PriceList />
      </section>
      <section className="mt-14">
        <h2 className="font-display text-2xl font-bold">재입고</h2>
        <RestockList />
      </section>
    </div>
  );
}
