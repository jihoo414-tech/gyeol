"use client";

import { useRouter } from "next/navigation";
import { useCallback, useEffect, useState } from "react";
import { api, ApiError, errorMessage } from "@/lib/client-api";

/** 로그인이 필요한 데이터를 불러옵니다. 로그인이 풀렸으면 로그인 화면으로 보냅니다. */
export function useMemberData<T>(path: string) {
  const router = useRouter();
  const [data, setData] = useState<T>();
  const [error, setError] = useState("");

  const load = useCallback(async () => {
    try {
      const next = await api<T>(path);
      setData(next);
      setError("");
    } catch (e) {
      if (e instanceof ApiError && e.status === 401) {
        setData(undefined);
        router.replace(`/login?next=${encodeURIComponent(window.location.pathname)}`);
      } else {
        setError(errorMessage(e));
      }
    }
  }, [path, router]);

  useEffect(() => {
    // eslint-disable-next-line react-hooks/set-state-in-effect -- 응답을 받은 뒤에만 상태를 바꿉니다.
    void load();
  }, [load]);

  return { data, error, load };
}

export function LoadState({ error }: { error: string }) {
  return error ? (
    <p role="alert" className="py-16 text-alert">
      {error}
    </p>
  ) : (
    <p role="status" className="py-16 text-muted">
      불러오는 중입니다
    </p>
  );
}
