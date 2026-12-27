"use client";

import { useCallback, useEffect, useRef, useState } from "react";
import { api, ApiError, errorMessage, needsLogin } from "@/lib/client-api";

type Options = {
  /** 주소가 같아도 이 값이 바뀌면 다시 불러옵니다. */
  reloadKey?: unknown;
  /** 넘기면 로그인이 풀렸을 때 오류를 보여 주는 대신 데이터를 비우고 부릅니다. useCallback으로 감싸 넘깁니다. */
  onLoginNeeded?: () => void;
  /** 볼 권한이 없어졌을 때 부릅니다. useCallback으로 감싸 넘깁니다. */
  onForbidden?: () => void;
};

/** path의 데이터를 불러옵니다. path가 null이면 정해질 때까지 기다립니다. */
export function useApiData<T>(path: string | null, { reloadKey, onLoginNeeded, onForbidden }: Options = {}) {
  const [data, setData] = useState<T>();
  const [error, setError] = useState("");
  const lastRequest = useRef(0);

  const load = useCallback(async () => {
    if (path === null) return;
    // 정렬이나 페이지를 빠르게 바꾸면 응답 순서가 뒤바뀔 수 있어 마지막 요청의 결과만 씁니다.
    const request = ++lastRequest.current;
    try {
      const next = await api<T>(path);
      if (request !== lastRequest.current) return;
      setData(next);
      setError("");
    } catch (e) {
      if (request !== lastRequest.current) return;
      if (onLoginNeeded && needsLogin(e)) {
        setData(undefined);
        onLoginNeeded();
        return;
      }
      setError(errorMessage(e));
      if (e instanceof ApiError && e.status === 403) {
        // 권한이 있을 때 받아 둔 고객 정보가 화면에 남지 않게 합니다.
        setData(undefined);
        onForbidden?.();
      }
    }
  }, [path, onLoginNeeded, onForbidden]);

  useEffect(() => {
    // eslint-disable-next-line react-hooks/set-state-in-effect -- 응답을 받은 뒤에만 상태를 바꿉니다.
    void load();
  }, [load, reloadKey]);

  return { data, error, load };
}
