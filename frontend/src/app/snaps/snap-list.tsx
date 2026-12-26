"use client";

import { useState } from "react";
import { ErrorText } from "@/components/error-text";
import { FilterButtons } from "@/components/filter-buttons";
import { LoadState } from "@/components/member-data";
import { Pager } from "@/components/pager";
import { SnapGrid } from "@/components/snap-grid";
import { useApiData } from "@/components/use-api-data";
import { SNAP_SORTS, type Page, type Snap, type SnapSort } from "@/lib/types";

/** productId를 넘기면 그 상품을 연결한 스냅만 보여 줍니다. */
export function SnapList({ productId }: { productId?: string }) {
  const [sort, setSort] = useState<SnapSort>("NEWEST");
  const [page, setPage] = useState(0);
  const params = new URLSearchParams({ sort, page: String(page), ...(productId && { productId }) });
  const { data, error } = useApiData<Page<Snap>>(`/api/snaps?${params}`);

  if (!data) return <LoadState error={error} />;
  if (data.totalItems === 0) {
    return <p className="py-16 text-lg">아직 올라온 스냅이 없습니다. 첫 코디를 올려 보세요.</p>;
  }
  return (
    <>
      <FilterButtons
        label="스냅 정렬"
        items={SNAP_SORTS}
        value={sort}
        onChange={(next) => {
          setSort(next);
          setPage(0);
        }}
      />
      <ErrorText className="mt-4">{error}</ErrorText>
      <div className="mt-4">
        <SnapGrid snaps={data.items} />
      </div>
      <Pager label="스냅 페이지" page={page} totalPages={data.totalPages} onChange={setPage} />
    </>
  );
}
