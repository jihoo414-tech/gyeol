"use client";

import { useState } from "react";
import { errorMessage } from "@/lib/client-api";

/** 저장 같은 요청 하나를 실행하고 진행 상태와 결과 문구를 관리합니다. */
export function useAction() {
  const [busy, setBusy] = useState(false);
  const [result, setResult] = useState<{ ok: boolean; text: string } | null>(null);

  async function run(action: () => Promise<unknown>, done = "") {
    setBusy(true);
    setResult(null);
    try {
      await action();
      setResult({ ok: true, text: done });
    } catch (e) {
      setResult({ ok: false, text: errorMessage(e) });
    } finally {
      setBusy(false);
    }
  }

  return { busy, result, run };
}
