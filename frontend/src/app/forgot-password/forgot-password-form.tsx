"use client";

import type { FormEvent } from "react";
import { ErrorText } from "@/components/error-text";
import { useAction } from "@/components/use-action";
import { api } from "@/lib/client-api";

export function ForgotPasswordForm() {
  const { busy, result, error, run } = useAction();

  function submit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    const form = event.currentTarget;
    const email = String(new FormData(form).get("email"));
    void run(async () => {
      await api("/api/auth/password-reset", "POST", { email });
      form.reset();
    }, `${email} 주소로 가입했다면 메일이 곧 도착합니다. 30분 안에 메일의 링크를 열어 주세요. 오지 않으면 스팸함과 이메일 주소를 확인해 주세요.`);
  }

  return (
    <>
      <p className="mt-4">가입한 이메일을 입력하면 비밀번호를 다시 정하는 링크를 보내 드립니다.</p>
      <form onSubmit={submit} className="mt-8 space-y-5">
        <label className="block">
          이메일
          <input name="email" type="email" required maxLength={190} autoComplete="email" className="field" />
        </label>
        <ErrorText>{error}</ErrorText>
        <button className="btn w-full" disabled={busy}>
          링크 받기
        </button>
      </form>
      <p role="status" className="mt-5">
        {result?.ok && result.text}
      </p>
    </>
  );
}
