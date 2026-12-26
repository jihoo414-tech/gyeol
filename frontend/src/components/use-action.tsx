"use client";

import Link from "next/link";
import { useState, type ReactNode } from "react";
import { errorMessage, loginHref, needsLogin } from "@/lib/client-api";

export type ActionResult = { ok: boolean; text: ReactNode };

/** 로그인이 풀렸으면 로그인 링크를 붙입니다. 쓰던 글이 사라지지 않게 화면을 저절로 옮기지는 않습니다. */
function failureText(error: unknown): ReactNode {
  if (!needsLogin(error)) return errorMessage(error);
  return (
    <>
      {errorMessage(error)}{" "}
      <Link href={loginHref()} className="font-semibold underline underline-offset-4">
        로그인하기
      </Link>
    </>
  );
}

/** 저장 같은 요청 하나를 실행하고 진행 상태와 결과 문구를 관리합니다. error는 실패했을 때만 글이 있습니다. */
export function useAction() {
  const [busy, setBusy] = useState(false);
  const [result, setResult] = useState<ActionResult | null>(null);

  async function run(action: () => Promise<unknown>, done = "") {
    setBusy(true);
    setResult(null);
    try {
      await action();
      setResult({ ok: true, text: done });
    } catch (e) {
      setResult({ ok: false, text: failureText(e) });
    } finally {
      setBusy(false);
    }
  }

  return { busy, result, error: result?.ok === false ? result.text : "", run, clear: () => setResult(null) };
}
