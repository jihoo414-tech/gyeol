import type { Metadata } from "next";
import { PointList } from "./point-list";

export const metadata: Metadata = { title: "적립금" };

export default function PointsPage() {
  return (
    <div className="mx-auto max-w-3xl px-4 pt-12">
      <h1 className="font-display text-4xl font-bold">적립금</h1>
      <PointList />
    </div>
  );
}
