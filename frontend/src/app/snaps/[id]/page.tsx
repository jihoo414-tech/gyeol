import type { Metadata } from "next";
import { notFound } from "next/navigation";
import { SnapView } from "./snap-view";

export const metadata: Metadata = { title: "스냅" };

export default async function SnapPage({ params }: PageProps<"/snaps/[id]">) {
  const { id } = await params;
  if (!/^\d{1,18}$/.test(id)) notFound();
  return (
    <div className="mx-auto max-w-6xl px-4 pt-8 md:pt-12">
      <SnapView id={id} />
    </div>
  );
}
