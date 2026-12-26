import type { Metadata } from "next";
import Link from "next/link";
import { MySnapList } from "./my-snap-list";

export const metadata: Metadata = { title: "내 스냅" };

export default function MySnapsPage() {
  return (
    <div className="mx-auto max-w-6xl px-4 pt-12">
      <div className="mb-8 flex flex-wrap items-center justify-between gap-4">
        <h1 className="font-display text-4xl font-bold">내 스냅</h1>
        <Link href="/snaps/new" className="btn">
          스냅 올리기
        </Link>
      </div>
      <MySnapList />
    </div>
  );
}
