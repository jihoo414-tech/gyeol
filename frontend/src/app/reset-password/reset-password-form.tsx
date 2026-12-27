"use client";

import Link from "next/link";
import type { FormEvent } from "react";
import { ErrorText } from "@/components/error-text";
import { useSession } from "@/components/session";
import { useAction } from "@/components/use-action";
import { api } from "@/lib/client-api";

export function ResetPasswordForm() {
  const { refresh } = useSession();
  const { busy, result, error, run } = useAction();

  function submit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    const form = event.currentTarget;
    const password = new FormData(form).get("password");
    // 토큰은 서버의 접속 기록에 남지 않게 주소의 # 뒤에 있습니다.
    const token = new URLSearchParams(window.location.hash.slice(1)).get("token") ?? "";
    void run(async () => {
      await api("/api/auth/password-reset/confirm", "POST", { token, password });
      form.reset();
      // 이 브라우저에 로그인되어 있었다면 함께 로그아웃됩니다.
      await refresh();
    }, "비밀번호를 바꾸고 모든 기기에서 로그아웃했습니다.");
  }

  if (result?.ok) {
    return (
      <>
        <p role="status" className="mt-4">
          {result.text}
        </p>
        <Link href="/login" className="btn mt-8 w-full">
          새 비밀번호로 로그인
        </Link>
      </>
    );
  }
  return (
    <>
      <form onSubmit={submit} className="mt-8 space-y-5">
        <label className="block">
          새 비밀번호
          <input
            name="password"
            type="password"
            required
            minLength={8}
            maxLength={64}
            autoComplete="new-password"
            className="field"
          />
          <span className="mt-1.5 block text-sm text-muted">8자 이상 입력해 주세요.</span>
        </label>
        <ErrorText>{error}</ErrorText>
        <button className="btn w-full" disabled={busy}>
          비밀번호 바꾸기
        </button>
      </form>
      <p className="mt-6 text-sm">
        <Link href="/forgot-password" className="underline underline-offset-4 hover:text-cobalt">
          링크 다시 받기
        </Link>
      </p>
    </>
  );
}
