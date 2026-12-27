"use client";

import Link from "next/link";
import { useRouter } from "next/navigation";
import { useState, type FormEvent, type MouseEvent } from "react";
import { api, nextPath } from "@/lib/client-api";
import { CodeField } from "./code-field";
import { ErrorText } from "./error-text";
import { useSession } from "./session";
import { useAction } from "./use-action";

type Account = { email: string; password: string; name: string };

export function AuthForm({ mode }: { mode: "login" | "signup" }) {
  const router = useRouter();
  const { refresh } = useSession();
  const { busy, result, error, run, clear } = useAction();
  /** 가입하려고 입력한 내용. 인증번호와 함께 다시 보내고, 가입하면 비웁니다. */
  const [account, setAccount] = useState<Account | null>(null);
  const [codeSent, setCodeSent] = useState(false);
  const signup = mode === "signup";

  async function login({ email, password }: Pick<Account, "email" | "password">) {
    await api("/api/auth/login", "POST", { email, password });
    const destination = nextPath();
    setAccount(null);
    setCodeSent(false);
    await refresh();
    router.push(destination);
  }

  function submit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    const form = event.currentTarget;
    const input = Object.fromEntries(new FormData(form)) as Account;
    void run(async () => {
      if (signup) {
        setAccount(input);
        // 메일을 쓰지 않는 서버에서는 인증번호 없이 바로 가입됩니다.
        const { codeSent } = await api<{ codeSent: boolean }>("/api/auth/signup", "POST", input);
        if (codeSent) {
          setCodeSent(true);
          return;
        }
      }
      await login(input);
      form.reset();
    });
  }

  function submitCode(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    if (!account) return;
    const code = new FormData(event.currentTarget).get("code");
    void run(async () => {
      await api("/api/auth/signup", "POST", { ...account, code });
      await login(account);
    });
  }

  function switchMode(event: MouseEvent) {
    // 로그인 후 돌아갈 주소를 유지한 채 화면만 바꿉니다.
    event.preventDefault();
    router.push(`${signup ? "/login" : "/signup"}${window.location.search}`);
  }

  if (codeSent && account) {
    return (
      <div className="mx-auto max-w-sm px-4 pt-16">
        <h1 className="font-display text-4xl font-bold">이메일 인증</h1>
        <p className="mt-4">
          <span className="font-semibold">{account.email}</span> 주소로 메일을 보냈습니다. 메일에 있는 인증번호를 10분 안에
          입력해 주세요.
        </p>
        <form onSubmit={submitCode} className="mt-8 space-y-5">
          <CodeField />
          <ErrorText>{error}</ErrorText>
          <button className="btn w-full" disabled={busy}>
            인증하고 가입하기
          </button>
        </form>
        <p role="status" className="mt-4 text-sm">
          {result?.ok && result.text}
        </p>
        <div className="mt-2 flex gap-x-5">
          <button
            type="button"
            disabled={busy}
            onClick={() => run(() => api("/api/auth/signup", "POST", account), "인증번호를 다시 보냈습니다.")}
            className="text-btn hover:text-cobalt"
          >
            인증번호 다시 받기
          </button>
          <button
            type="button"
            disabled={busy}
            onClick={() => {
              clear();
              setCodeSent(false);
            }}
            className="text-btn hover:text-cobalt"
          >
            이메일 고치기
          </button>
        </div>
        <p className="mt-4 text-sm text-muted">
          메일이 오지 않으면 스팸함과 이메일 주소를 확인해 주세요. 이미 가입한 이메일이면 인증번호 대신 안내 메일이
          갑니다.
        </p>
      </div>
    );
  }

  return (
    <div className="mx-auto max-w-sm px-4 pt-16">
      <h1 className="font-display text-4xl font-bold">{signup ? "회원가입" : "로그인"}</h1>
      <form onSubmit={submit} className="mt-8 space-y-5">
        {signup && (
          <label className="block">
            이름
            <input
              name="name"
              required
              maxLength={30}
              autoComplete="name"
              defaultValue={account?.name}
              className="field"
            />
          </label>
        )}
        <label className="block">
          이메일
          <input
            name="email"
            type="email"
            required
            maxLength={190}
            autoComplete="email"
            defaultValue={account?.email}
            className="field"
          />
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
            defaultValue={account?.password}
            className="field"
          />
          {signup && <span className="mt-1.5 block text-sm text-muted">8자 이상 입력해 주세요.</span>}
        </label>
        <ErrorText>{error}</ErrorText>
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
      {!signup && (
        <p className="mt-3 text-sm">
          <Link href="/forgot-password" className="underline underline-offset-4 hover:text-cobalt">
            비밀번호를 잊으셨나요?
          </Link>
        </p>
      )}
    </div>
  );
}
