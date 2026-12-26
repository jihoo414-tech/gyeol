"use client";

import Link from "next/link";
import { useRouter } from "next/navigation";
import { useState, type FormEvent } from "react";
import { api, errorMessage, nextPath } from "@/lib/client-api";
import { useSession } from "./session";

export function AuthForm({ mode }: { mode: "login" | "signup" }) {
  const router = useRouter();
  const { refresh } = useSession();
  const [error, setError] = useState("");
  const [busy, setBusy] = useState(false);
  const signup = mode === "signup";

  async function submit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    const form = event.currentTarget;
    const { email, password, name } = Object.fromEntries(new FormData(form));
    setBusy(true);
    setError("");
    try {
      if (signup) await api("/api/auth/signup", "POST", { email, password, name });
      await api("/api/auth/login", "POST", { email, password });
      const destination = nextPath();
      form.reset();
      await refresh();
      router.push(destination);
    } catch (e) {
      setError(errorMessage(e));
    } finally {
      setBusy(false);
    }
  }

  function switchMode(event: React.MouseEvent) {
    // 로그인 후 돌아갈 주소를 유지한 채 화면만 바꿉니다.
    event.preventDefault();
    router.push(`${signup ? "/login" : "/signup"}${window.location.search}`);
  }

  return (
    <div className="mx-auto max-w-sm px-4 pt-16">
      <h1 className="font-display text-4xl font-bold">{signup ? "회원가입" : "로그인"}</h1>
      <form onSubmit={submit} className="mt-8 space-y-5">
        {signup && (
          <label className="block">
            이름
            <input name="name" required maxLength={30} autoComplete="name" className="field" />
          </label>
        )}
        <label className="block">
          이메일
          <input name="email" type="email" required maxLength={190} autoComplete="email" className="field" />
        </label>
        <label className="block">
          비밀번호
          <input
            name="password"
            type="password"
            required
            minLength={signup ? 8 : undefined}
            maxLength={64}
            autoComplete={signup ? "new-password" : "current-password"}
            className="field"
          />
          {signup && <span className="mt-1.5 block text-sm text-muted">8자 이상 입력해 주세요.</span>}
        </label>
        {error && (
          <p role="alert" className="text-alert">
            {error}
          </p>
        )}
        <button className="btn w-full" disabled={busy}>
          {signup ? "가입하기" : "로그인"}
        </button>
      </form>
      <p className="mt-6 text-sm">
        {signup ? "이미 계정이 있나요?" : "처음 오셨나요?"}{" "}
        <Link
          href={signup ? "/login" : "/signup"}
          onClick={switchMode}
          className="font-semibold text-cobalt underline underline-offset-4"
        >
          {signup ? "로그인" : "회원가입"}
        </Link>
      </p>
    </div>
  );
}
