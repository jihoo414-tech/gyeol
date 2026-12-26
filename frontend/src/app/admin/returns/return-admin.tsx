"use client";

import { useState, type FormEvent } from "react";
import { LoadState, useMemberData } from "@/components/member-data";
import { Pager } from "@/components/pager";
import { api } from "@/lib/client-api";
import {
  orderDate,
  RETURN_REASON,
  RETURN_STATUS,
  returnKind,
  returnStatus,
  won,
  type AdminReturn,
  type Page,
  type ReturnInfo,
  type ReturnStatus,
} from "@/lib/types";
import { ResultText } from "../result-text";
import { useAction } from "../use-action";

const FILTERS: { value: ReturnStatus | ""; label: string }[] = [
  { value: "", label: "전체" },
  ...(Object.keys(RETURN_STATUS) as ReturnStatus[]).map((value) => ({ value, label: RETURN_STATUS[value] })),
];

const refundText = (info: ReturnInfo) =>
  won(info.refundPrice) + (info.refundPoints > 0 ? `과 적립금 ${won(info.refundPoints)}` : "");

export function ReturnAdmin() {
  const [status, setStatus] = useState<ReturnStatus | "">("REQUESTED");
  const [page, setPage] = useState(0);
  const [rejecting, setRejecting] = useState<number | null>(null);
  const params = new URLSearchParams({ page: String(page), ...(status && { status }) });
  const { data, error, load } = useMemberData<Page<AdminReturn>>(`/api/admin/returns?${params}`);
  const { busy, result, run } = useAction();

  const process = (path: string, done: string, body?: unknown) =>
    run(async () => {
      try {
        await api(path, "POST", body);
      } finally {
        // 다른 관리자가 먼저 처리했을 수도 있으니 실패해도 목록을 새로 읽습니다.
        await load();
        setRejecting(null);
      }
    }, done);

  function complete(item: AdminReturn) {
    const { info } = item;
    const action =
      info.exchangeSize === null
        ? `${refundText(info)}을 환불하고 반품을 완료합니다.`
        : `${info.exchangeSize} 사이즈 ${info.quantity}개를 보내고 교환을 완료합니다.`;
    if (!window.confirm(`상품을 돌려받았나요? ${action}`)) return;
    void process(`/api/admin/returns/${info.id}/complete`, `${returnKind(info)} ${info.id}번을 완료했습니다.`);
  }

  function reject(event: FormEvent<HTMLFormElement>, info: ReturnInfo) {
    event.preventDefault();
    const reason = new FormData(event.currentTarget).get("reason");
    void process(`/api/admin/returns/${info.id}/reject`, `${returnKind(info)} ${info.id}번을 거절했습니다.`, { reason });
  }

  return (
    <>
      <h1 className="font-display text-4xl font-bold">반품·교환 관리</h1>
      <p className="mt-3 text-muted">완료하면 단순 변심과 사이즈 사유만 재고로 돌아갑니다. 교환해서 보낼 사이즈의 재고는 신청할 때 이미 뺐고,
        거절하면 되돌립니다.</p>
      <div role="group" aria-label="처리 상태" className="mt-6 flex flex-wrap gap-x-5 text-sm">
        {FILTERS.map((filter) => (
          <button
            key={filter.value}
            type="button"
            aria-pressed={filter.value === status}
            onClick={() => {
              setStatus(filter.value);
              setPage(0);
            }}
            className="min-h-11 cursor-pointer text-muted hover:text-cobalt aria-pressed:font-semibold aria-pressed:text-ink"
          >
            {filter.label}
          </button>
        ))}
      </div>
      <ResultText result={result} />
      {error && data && (
        <p role="alert" className="text-alert">
          {error}
        </p>
      )}
      {!data ? (
        <LoadState error={error} />
      ) : data.items.length === 0 ? (
        <p className="py-10 text-muted">해당하는 신청이 없습니다.</p>
      ) : (
        <ul className="mt-2 border-t border-ink">
          {data.items.map((item) => {
            const { info } = item;
            return (
              <li key={info.id} className="flex flex-wrap items-center gap-x-6 gap-y-3 border-b border-line py-5">
                <div className="min-w-60 flex-1">
                  <p className="text-sm text-muted">
                    {returnKind(info)} {info.id}, 주문 {item.orderId}, {orderDate(info.requestedAt)}
                  </p>
                  <p>
                    {item.productName}{" "}
                    <span className="text-sm text-muted">
                      ({item.size}
                      {info.exchangeSize !== null && ` → ${info.exchangeSize}`}, {info.quantity}개)
                    </span>
                  </p>
                  <p className="text-sm break-words">
                    {RETURN_REASON[info.reason]}
                    {info.detail && `: ${info.detail}`}
                  </p>
                  <p className="text-sm text-muted">
                    {item.receiverName}, {item.phone}, {item.address}
                  </p>
                  {info.rejectReason && <p className="text-sm text-alert">거절 사유: {info.rejectReason}</p>}
                </div>
                <div className="sm:text-right">
                  <p className={info.status === "REJECTED" ? "text-alert" : "font-semibold"}>
                    {returnStatus(info)}
                  </p>
                  {info.exchangeSize === null && <p>{refundText(info)}</p>}
                </div>
                {info.status === "REQUESTED" && rejecting !== info.id && (
                  <div className="flex items-center gap-4">
                    <button type="button" className="btn" disabled={busy} onClick={() => complete(item)}>
                      {returnKind(info)} 완료
                    </button>
                    <button
                      type="button"
                      disabled={busy}
                      onClick={() => setRejecting(info.id)}
                      className="min-h-11 cursor-pointer text-muted underline underline-offset-4 hover:text-alert"
                    >
                      거절
                    </button>
                  </div>
                )}
                {info.status === "REQUESTED" && rejecting === info.id && (
                  <form onSubmit={(event) => reject(event, info)} className="flex w-full flex-wrap items-end gap-4">
                    <label className="min-w-60 flex-1">
                      거절 사유
                      <input name="reason" required maxLength={200} autoFocus className="field" />
                    </label>
                    <button type="submit" className="btn" disabled={busy}>
                      거절하기
                    </button>
                    <button
                      type="button"
                      onClick={() => setRejecting(null)}
                      className="min-h-12 cursor-pointer text-muted underline underline-offset-4"
                    >
                      닫기
                    </button>
                  </form>
                )}
              </li>
            );
          })}
        </ul>
      )}
      {data && <Pager label="반품·교환 페이지" page={page} totalPages={data.totalPages} onChange={setPage} />}
    </>
  );
}
