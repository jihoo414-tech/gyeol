"use client";

import { useState } from "react";
import { ErrorText } from "@/components/error-text";
import { FilterButtons } from "@/components/filter-buttons";
import { LoadState, useMemberData } from "@/components/member-data";
import { Pager } from "@/components/pager";
import { useAction } from "@/components/use-action";
import { api } from "@/lib/client-api";
import { koreanDateTime } from "@/lib/format";
import { MAIL_STATUS, type Mail, type MailStatus, type Page } from "@/lib/types";
import { ResultText } from "../result-text";

const FILTERS: { value: MailStatus | ""; label: string }[] = [
  ...(Object.keys(MAIL_STATUS) as MailStatus[]).map((value) => ({ value, label: MAIL_STATUS[value] })),
  { value: "", label: "전체" },
];

function statusText(mail: Mail) {
  if (mail.sentAt) return `${koreanDateTime(mail.sentAt)}에 보냄`;
  if (mail.status === "FAILED") return `${mail.attempts}번 시도하고 멈춤`;
  if (mail.attempts === 0) return "곧 보냅니다";
  return `${mail.attempts}번 시도함, 다음 시도 ${koreanDateTime(mail.nextAttemptAt!)}`;
}

export function MailAdmin() {
  const [status, setStatus] = useState<MailStatus | "">("FAILED");
  const [page, setPage] = useState(0);
  const params = new URLSearchParams({ page: String(page), ...(status && { status }) });
  const { data, error, load } = useMemberData<Page<Mail>>(`/api/admin/mails?${params}`);
  const { busy, result, run } = useAction();

  const retry = (path: string) =>
    run(async () => {
      try {
        await api(`/api/admin/mails${path}/retry`, "POST");
      } finally {
        // 다른 관리자가 먼저 눌렀을 수도 있으니 실패해도 목록을 새로 읽습니다.
        await load();
      }
    }, "곧 다시 보냅니다.");

  return (
    <>
      <h1 className="font-display text-4xl font-bold">메일 관리</h1>
      <p className="mt-3 text-muted">
        보내지 못한 메일은 간격을 늘리며 여섯 번까지 저절로 다시 보냅니다. 그래도 안 되면 실패로 남고, 끝난 메일은 30일 뒤에
        지웁니다.
      </p>
      <FilterButtons
        label="메일 상태"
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
        <p className="py-10 text-muted">해당하는 메일이 없습니다.</p>
      ) : (
        <>
          {status === "FAILED" && (
            <button
              type="button"
              className="btn mt-2 mb-4"
              disabled={busy}
              onClick={() => {
                if (window.confirm(`실패한 메일 ${data.totalItems}통을 모두 다시 보낼까요?`)) void retry("");
              }}
            >
              모두 다시 보내기
            </button>
          )}
          <ul className="mt-2 border-t border-ink">
            {data.items.map((mail) => (
              <li key={mail.id} className="flex items-start gap-4 border-b border-line py-5">
                <div className="min-w-0 flex-1 break-words">
                  <p className="text-sm">
                    <span className={`font-semibold ${mail.status === "FAILED" ? "text-alert" : ""}`}>
                      {MAIL_STATUS[mail.status]}
                    </span>{" "}
                    <span className="text-muted">{statusText(mail)}</span>
                  </p>
                  <p className="mt-1">{mail.subject}</p>
                  <p className="mt-1 text-sm text-muted">
                    {mail.recipient}, {koreanDateTime(mail.createdAt)}에 만듦
                  </p>
                  {mail.lastError && <p className="mt-1 text-sm text-muted">이유: {mail.lastError}</p>}
                </div>
                {mail.status === "FAILED" && (
                  <button
                    type="button"
                    aria-label={`${mail.recipient}에게 다시 보내기`}
                    className="shrink-0 text-btn hover:text-cobalt"
                    disabled={busy}
                    onClick={() => void retry(`/${mail.id}`)}
                  >
                    다시 보내기
                  </button>
                )}
              </li>
            ))}
          </ul>
        </>
      )}
      {data && <Pager label="메일 페이지" page={page} totalPages={data.totalPages} onChange={setPage} />}
    </>
  );
}
