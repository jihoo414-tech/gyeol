import type { Metadata } from "next";
import { AlertList } from "./alert-list";

export const metadata: Metadata = { title: "재입고 알림" };

export default function RestockAlertsPage() {
  return (
    <div className="mx-auto max-w-3xl px-4 pt-12">
      <h1 className="font-display text-4xl font-bold">재입고 알림</h1>
      <AlertList />
    </div>
  );
}
