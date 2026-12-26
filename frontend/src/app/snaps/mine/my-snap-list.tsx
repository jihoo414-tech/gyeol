"use client";

import { useState } from "react";
import { ErrorText } from "@/components/error-text";
import { LoadState, useMemberData } from "@/components/member-data";
import { Pager } from "@/components/pager";
import { SnapGrid } from "@/components/snap-grid";
import type { Page, Snap } from "@/lib/types";

export function MySnapList() {
  const [page, setPage] = useState(0);
  const { data, error } = useMemberData<Page<Snap>>(`/api/snaps/mine?page=${page}`);

  if (!data) return <LoadState error={error} />;
  if (data.totalItems === 0) return <p className="py-8 text-lg">아직 올린 스냅이 없습니다.</p>;
  return (
    <>
      <ErrorText className="mb-4">{error}</ErrorText>
      <SnapGrid snaps={data.items} />
      <Pager label="내 스냅 페이지" page={page} totalPages={data.totalPages} onChange={setPage} />
    </>
  );
}
