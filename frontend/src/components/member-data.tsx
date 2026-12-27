"use client";

import { useRouter } from "next/navigation";
import { useCallback, useEffect, useRef } from "react";
import { loginHref } from "@/lib/client-api";
import { ErrorText } from "./error-text";
import { useSession } from "./session";
import { useApiData } from "./use-api-data";

/**
 * 로그인이 필요한 데이터를 불러옵니다. 로그인이 풀렸으면 로그인 화면으로 보내고,
 * 브랜드 담당에서 해제된 것처럼 권한이 없어졌으면 회원 정보를 다시 받아 메뉴와 화면을 맞춥니다.
 */
export function useMemberData<T>(path: string) {
  const router = useRouter();
  const { refresh } = useSession();
  const visible = useRef(false);

  useEffect(() => {
    visible.current = true;
    return () => {
      visible.current = false;
    };
  }, []);

  const onLoginNeeded = useCallback(() => {
    // 로그아웃하며 떠난 화면의 응답이 늦게 와도 새 화면을 로그인 화면으로 바꾸지 않습니다.
    if (visible.current) router.replace(loginHref());
  }, [router]);

  return useApiData<T>(path, { onLoginNeeded, onForbidden: refresh });
}

export function LoadState({ error }: { error: string }) {
  return error ? (
    <ErrorText className="py-16">{error}</ErrorText>
  ) : (
    <p role="status" className="py-16 text-muted">
      불러오는 중입니다
    </p>
  );
}
