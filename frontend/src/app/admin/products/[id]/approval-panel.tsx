"use client";

import type { FormEvent } from "react";
import { useManageArea } from "@/components/manage-area";
import { useAction } from "@/components/use-action";
import { api } from "@/lib/client-api";
import { PRODUCT_APPROVAL, type ProductApproval } from "@/lib/types";
import { ResultText } from "../../result-text";

/** 아직 승인받지 않은 상품에만 보입니다. 관리자는 승인하거나 거절하고, 담당자는 거절된 상품의 승인을 다시 요청합니다. */
export function ApprovalPanel({
  url,
  approval,
  rejectReason,
  onChange,
}: {
  url: string;
  approval: ProductApproval;
  rejectReason: string | null;
  onChange: () => Promise<void>;
}) {
  const area = useManageArea();
  const { busy, result, run } = useAction();

  function send(action: string, body?: object) {
    void run(async () => {
      try {
        await api(`${url}/${action}`, "POST", body);
      } finally {
        // 다른 관리자가 먼저 처리했을 수도 있으니 실패해도 새로 읽습니다.
        await onChange();
      }
    });
  }

  function reject(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    send("reject", { reason: new FormData(event.currentTarget).get("reason") });
  }

  return (
    <section aria-label="상품 승인" className="mt-6 max-w-2xl border-l-4 border-cobalt pl-4">
      <p className="font-semibold">{PRODUCT_APPROVAL[approval]}</p>
      {approval === "REJECTED" && <p className="mt-1">거절 사유: {rejectReason}</p>}
      {area === "/partner" ? (
        approval === "PENDING" ? (
          <p className="mt-1 text-sm text-muted">관리자가 승인하면 바로 판매를 시작합니다. 그 전에도 사진과 정보를 고칠 수 있습니다.</p>
        ) : (
          <>
            <p className="mt-1 text-sm text-muted">상품을 고친 뒤 다시 요청해 주세요.</p>
            <button type="button" className="btn mt-4" disabled={busy} onClick={() => send("request-approval")}>
              다시 승인 요청하기
            </button>
          </>
        )
      ) : approval === "PENDING" ? (
        <>
          <p className="mt-1 text-sm text-muted">승인하면 바로 판매를 시작합니다.</p>
          <button type="button" className="btn mt-4" disabled={busy} onClick={() => send("approve")}>
            승인하기
          </button>
          <form onSubmit={reject} className="mt-4 flex items-end gap-3">
            <label className="flex-1">
              거절 사유
              <input name="reason" required maxLength={200} className="field" />
            </label>
            <button className="btn shrink-0" disabled={busy}>
              거절하기
            </button>
          </form>
        </>
      ) : (
        <p className="mt-1 text-sm text-muted">담당자가 고쳐서 다시 요청하면 승인할 수 있습니다.</p>
      )}
      {result?.ok === false && <ResultText result={result} />}
    </section>
  );
}
