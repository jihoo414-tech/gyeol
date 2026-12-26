"use client";

import Link from "next/link";
import { SnapGrid } from "@/components/snap-grid";
import { useApiData } from "@/components/use-api-data";
import type { Page, Snap } from "@/lib/types";

const PREVIEW_SIZE = 4;

/** 불러오지 못해도 상품은 볼 수 있어야 하므로 오류를 보여 주지 않습니다. */
export function ProductSnaps({ productId }: { productId: number }) {
  const { data } = useApiData<Page<Snap>>(`/api/snaps?productId=${productId}&sort=POPULAR`);
  if (!data) return null;
  return (
    <section aria-labelledby="snaps-title" className="border-t border-ink pt-8 md:col-span-2">
      <div className="flex flex-wrap items-baseline justify-between gap-x-4">
        <h2 id="snaps-title" className="font-display text-2xl font-bold">
          이 상품의 스냅{data.totalItems > 0 && ` ${data.totalItems}`}
        </h2>
        <div className="flex gap-5 text-sm">
          {data.totalItems > PREVIEW_SIZE && (
            <Link
              href={`/snaps?productId=${productId}`}
              className="py-2 underline underline-offset-4 hover:text-cobalt"
            >
              모두 보기
            </Link>
          )}
          <Link
            href={`/snaps/new?productId=${productId}`}
            className="py-2 underline underline-offset-4 hover:text-cobalt"
          >
            스냅 올리기
          </Link>
        </div>
      </div>
      {data.totalItems === 0 ? (
        <p className="mt-4 text-muted">아직 스냅이 없습니다. 이 상품으로 코디한 사진을 올려 보세요.</p>
      ) : (
        <div className="mt-6">
          <SnapGrid snaps={data.items.slice(0, PREVIEW_SIZE)} />
        </div>
      )}
    </section>
  );
}
