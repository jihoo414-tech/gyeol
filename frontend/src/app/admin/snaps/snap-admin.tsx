"use client";

import Image from "next/image";
import Link from "next/link";
import { useState } from "react";
import { ErrorText } from "@/components/error-text";
import { FilterButtons } from "@/components/filter-buttons";
import { LoadState, useMemberData } from "@/components/member-data";
import { Pager } from "@/components/pager";
import { useAction } from "@/components/use-action";
import { api } from "@/lib/client-api";
import { koreanDateTime } from "@/lib/format";
import { imageSrc, REPORT_REASON, type AdminSnap, type Page } from "@/lib/types";
import { ResultText } from "../result-text";

const FILTERS = [
  { value: "REPORTED", label: "신고됨" },
  { value: "HIDDEN", label: "숨김" },
  { value: "", label: "전체" },
];

export function SnapAdmin() {
  const [status, setStatus] = useState("REPORTED");
  const [page, setPage] = useState(0);
  const params = new URLSearchParams({ page: String(page), ...(status && { status }) });
  const { data, error, load } = useMemberData<Page<AdminSnap>>(`/api/admin/snaps?${params}`);
  const { busy, result, run } = useAction();

  const review = (id: number, hidden: boolean, done: string) =>
    run(async () => {
      try {
        await api(`/api/admin/snaps/${id}/hidden`, "PUT", { hidden });
      } finally {
        // 올린 사람이 먼저 지웠을 수도 있으니 실패해도 목록을 새로 읽습니다.
        await load();
      }
    }, done);

  return (
    <>
      <h1 className="font-display text-4xl font-bold">스냅 관리</h1>
      <FilterButtons
        label="스냅 상태"
        items={FILTERS}
        value={status}
        onChange={(next) => {
          setStatus(next);
          setPage(0);
        }}
      />
      <ResultText result={result} />
      {data && <ErrorText>{error}</ErrorText>}
      {!data ? (
        <LoadState error={error} />
      ) : data.items.length === 0 ? (
        <p className="py-10 text-muted">해당하는 스냅이 없습니다.</p>
      ) : (
        <ul className="mt-2 border-t border-ink">
          {data.items.map(({ snap, content, createdAt, reports }) => (
            <li key={snap.id} className="flex gap-5 border-b border-line py-5">
              <Link href={`/snaps/${snap.id}`} className="relative block h-40 w-30 shrink-0 bg-white">
                <Image
                  src={imageSrc(snap.imageId)}
                  alt={`스냅 ${snap.id} 보기`}
                  fill
                  sizes="120px"
                  className="object-cover"
                />
              </Link>
              <div className="min-w-0">
                <p className="font-semibold">
                  스냅 {snap.id}, {snap.author}
                  {snap.hidden && <span className="text-alert"> (숨김)</span>}
                </p>
                <p className="text-sm text-muted">{koreanDateTime(createdAt)}</p>
                {content && <p className="mt-2 wrap-anywhere whitespace-pre-line">{content}</p>}
                {reports.length > 0 && (
                  <ul aria-label="신고 내용" className="mt-2 text-sm text-alert">
                    {reports.map((report) => (
                      <li key={report.id}>
                        {REPORT_REASON[report.reason]} ({koreanDateTime(report.createdAt)})
                      </li>
                    ))}
                  </ul>
                )}
                <div className="mt-1 flex flex-wrap gap-x-5">
                  {!snap.hidden && (
                    <button
                      type="button"
                      className="text-btn hover:text-alert"
                      disabled={busy}
                      onClick={() => review(snap.id, true, `스냅 ${snap.id}번을 숨겼습니다.`)}
                    >
                      숨기기
                    </button>
                  )}
                  {(snap.hidden || reports.length > 0) && (
                    <button
                      type="button"
                      className="text-btn hover:text-cobalt"
                      disabled={busy}
                      onClick={() =>
                        review(
                          snap.id,
                          false,
                          snap.hidden ? `스냅 ${snap.id}번을 다시 보여 줍니다.` : `스냅 ${snap.id}번의 신고를 확인했습니다.`,
                        )
                      }
                    >
                      {snap.hidden ? "다시 보이기" : "문제 없음"}
                    </button>
                  )}
                </div>
              </div>
            </li>
          ))}
        </ul>
      )}
      {data && <Pager label="스냅 페이지" page={page} totalPages={data.totalPages} onChange={setPage} />}
    </>
  );
}
