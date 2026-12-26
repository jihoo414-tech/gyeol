"use client";

import { useState, type FormEvent } from "react";
import { ErrorText } from "@/components/error-text";
import { useAction } from "@/components/use-action";
import { api } from "@/lib/client-api";
import { REPORT_REASON } from "@/lib/types";

export function ReportBox({
  snapId,
  reported,
  onReported,
}: {
  snapId: string;
  reported: boolean;
  onReported: () => Promise<void>;
}) {
  const [open, setOpen] = useState(false);
  const { busy, error, run, clear } = useAction();

  if (reported) {
    return (
      <p role="status" className="mt-6 text-sm text-muted">
        신고한 스냅입니다. 관리자가 확인합니다.
      </p>
    );
  }
  if (!open) {
    return (
      <button type="button" className="text-btn mt-6 text-muted hover:text-alert" onClick={() => setOpen(true)}>
        신고하기
      </button>
    );
  }

  function submit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    const reason = new FormData(event.currentTarget).get("reason");
    void run(async () => {
      await api(`/api/snaps/${snapId}/reports`, "POST", { reason });
      setOpen(false);
      await onReported();
    });
  }

  return (
    <form onSubmit={submit} className="mt-6 bg-white p-5">
      <fieldset>
        <legend className="font-semibold">신고하는 이유</legend>
        <div className="mt-2">
          {Object.entries(REPORT_REASON).map(([value, label]) => (
            <label key={value} className="flex min-h-11 cursor-pointer items-center gap-2">
              <input type="radio" name="reason" value={value} required className="size-5 accent-cobalt" />
              {label}
            </label>
          ))}
        </div>
      </fieldset>
      <ErrorText className="mt-3">{error}</ErrorText>
      <div className="mt-3 flex items-center gap-4">
        <button className="btn" disabled={busy}>
          신고 보내기
        </button>
        <button
          type="button"
          className="text-btn"
          disabled={busy}
          onClick={() => {
            clear();
            setOpen(false);
          }}
        >
          취소
        </button>
      </div>
    </form>
  );
}
