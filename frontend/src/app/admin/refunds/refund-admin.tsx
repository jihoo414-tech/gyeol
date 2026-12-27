"use client";

import { useState } from "react";
import { ErrorText } from "@/components/error-text";
import { FilterButtons } from "@/components/filter-buttons";
import { LoadState, useMemberData } from "@/components/member-data";
import { Pager } from "@/components/pager";
import { useAction } from "@/components/use-action";
import { api } from "@/lib/client-api";
import { koreanDateTime, won } from "@/lib/format";
import { REFUND_STATUS, type Page, type Refund, type RefundStatus } from "@/lib/types";
import { ResultText } from "../result-text";

const FILTERS: { value: RefundStatus | ""; label: string }[] = [
  ...(Object.keys(REFUND_STATUS) as RefundStatus[]).map((value) => ({ value, label: REFUND_STATUS[value] })),
  { value: "", label: "전체" },
];

function statusText(refund: Refund) {
  if (refund.finishedAt) return `${koreanDateTime(refund.finishedAt)}에 환불함`;
  if (refund.status === "FAILED") return `${refund.attempts}번 시도하고 멈춤`;
  if (refund.attempts === 0) return "곧 환불합니다";
  return `${refund.attempts}번 시도함, 다음 시도 ${koreanDateTime(refund.nextAttemptAt!)}`;
}

export function RefundAdmin() {
  const [status, setStatus] = useState<RefundStatus | "">("FAILED");
  const [page, setPage] = useState(0);
  const params = new URLSearchParams({ page: String(page), ...(status && { status }) });
  const { data, error, load } = useMemberData<Page<Refund>>(`/api/admin/refunds?${params}`);
  const { busy, result, run } = useAction();

  const retry = (id: number) =>
    run(async () => {
      try {
        await api(`/api/admin/refunds/${id}/retry`, "POST");
      } finally {
        // 다른 관리자가 먼저 눌렀을 수도 있으니 실패해도 목록을 새로 읽습니다.
        await load();
      }
    }, "곧 다시 환불합니다.");

  return (
    <>
      <h1 className="font-display text-4xl font-bold">환불 관리</h1>
      <p className="mt-3 text-muted">
        주문을 취소하거나 반품을 완료하면 결제사에 저절로 환불을 요청합니다. 여섯 번까지 다시 시도하고, 그래도 안 되면 실패로
        남습니다. 이미 환불된 금액은 다시 시도해도 두 번 나가지 않습니다.
      </p>
      <FilterButtons
        label="환불 상태"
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
        <p className="py-10 text-muted">해당하는 환불이 없습니다.</p>
      ) : (
        <ul className="mt-2 border-t border-ink">
          {data.items.map((refund) => (
            <li key={refund.id} className="flex items-start gap-4 border-b border-line py-5">
              <div className="min-w-0 flex-1">
                <p className="text-sm">
                  <span className={`font-semibold ${refund.status === "FAILED" ? "text-alert" : ""}`}>
                    {REFUND_STATUS[refund.status]}
                  </span>{" "}
                  <span className="text-muted">{statusText(refund)}</span>
                </p>
                <p className="mt-1 font-semibold">{won(refund.amount)}</p>
                <p className="mt-1 text-sm text-muted">
                  주문 {refund.orderId}, {refund.reason}, {koreanDateTime(refund.createdAt)}에 요청
                </p>
                {refund.lastError && <p className="mt-1 text-sm text-muted">이유: {refund.lastError}</p>}
              </div>
              {refund.status === "FAILED" && (
                <button
                  type="button"
                  aria-label={`주문 ${refund.orderId} 다시 환불하기`}
                  className="shrink-0 text-btn hover:text-cobalt"
                  disabled={busy}
                  onClick={() => void retry(refund.id)}
                >
                  다시 환불하기
                </button>
              )}
            </li>
          ))}
        </ul>
      )}
      {data && <Pager label="환불 페이지" page={page} totalPages={data.totalPages} onChange={setPage} />}
    </>
  );
}
