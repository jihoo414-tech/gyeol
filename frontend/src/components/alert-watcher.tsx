"use client";

import { usePathname } from "next/navigation";
import { useEffect } from "react";
import { useSession } from "./session";

/** 화면을 옮기거나 브라우저 탭으로 돌아올 때 새 재입고 알림이 있는지 확인합니다. */
export function AlertWatcher() {
  const pathname = usePathname();
  const { member, refreshAlerts } = useSession();
  const memberId = member?.id;

  useEffect(() => {
    if (!memberId) return;
    const check = () => {
      if (document.visibilityState === "visible") void refreshAlerts();
    };
    check();
    document.addEventListener("visibilitychange", check);
    return () => document.removeEventListener("visibilitychange", check);
  }, [memberId, pathname, refreshAlerts]);

  return null;
}
