"use client";

import { useState, type FormEvent } from "react";
import { api } from "@/lib/client-api";
import { CodeField } from "./code-field";
import { ErrorText } from "./error-text";
import { useMemberData } from "./member-data";
import { useSession } from "./session";
import { useAction } from "./use-action";

/** 알림 메일을 받으려면 이메일을 인증하라는 안내. 이미 인증했거나 메일을 쓰지 않는 서버면 아무것도 보이지 않습니다. */
export function EmailVerification() {
  const { data, load } = useMemberData<{ verified: boolean; available: boolean }>("/api/email-verification");
  const { member } = useSession();
  const { busy, result, error, run } = useAction();
  const [sent, setSent] = useState(false);
  const [done, setDone] = useState(false);

  if (done) {
    return (
      <p role="status" className="mt-6 border border-line bg-white p-5">
        이메일을 인증했습니다. 이제 알림을 메일로도 보내 드립니다.
      </p>
    );
  }
  if (!data || data.verified || !data.available) return null;

  const send = () =>
    run(async () => {
      try {
        await api("/api/email-verification", "POST");
        setSent(true);
      } finally {
        // 다른 창에서 이미 인증했으면 안내를 없앱니다.
        await load();
      }
    }, "인증번호를 보냈습니다. 10분 안에 입력해 주세요.");

  function confirm(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    const code = new FormData(event.currentTarget).get("code");
    void run(async () => {
      await api("/api/email-verification/confirm", "POST", { code });
      setDone(true);
    });
  }

  return (
    <section aria-label="이메일 인증" className="mt-6 border border-line bg-white p-5">
      <p>
        이메일을 인증하면 알림을 메일로도 보내 드립니다. <span className="text-muted">{member?.email}</span>
      </p>
      {sent && (
        <form onSubmit={confirm} className="mt-4 flex max-w-sm items-end gap-3">
          <div className="min-w-0 flex-1">
            <CodeField />
          </div>
          <button className="btn shrink-0" disabled={busy}>
            인증하기
          </button>
        </form>
      )}
      <ErrorText className="mt-3">{error}</ErrorText>
      <p role="status" className="mt-3 text-sm text-muted">
        {result?.ok && result.text}
      </p>
      <button
        type="button"
        disabled={busy}
        onClick={send}
        className={sent ? "text-btn hover:text-cobalt" : "btn mt-4"}
      >
        {sent ? "인증번호 다시 받기" : "인증번호 받기"}
      </button>
    </section>
  );
}
