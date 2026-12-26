"use client";

import Link from "next/link";
import type { ReactNode } from "react";
import { LoadState } from "@/components/member-data";
import { useSession } from "@/components/session";

/** 화면만 가립니다. 실제 권한은 서버가 /api/admin 요청마다 확인합니다. */
export function AdminGate({ children }: { children: ReactNode }) {
  const { member } = useSession();
  if (member === undefined) return <LoadState error="" />;
  if (member?.role !== "ADMIN") {
    return (
      <div className="py-8">
        <p className="text-lg">관리자만 볼 수 있는 화면입니다.</p>
        <Link href={member ? "/" : "/login?next=/admin/products"} className="btn mt-6">
          {member ? "홈으로 가기" : "관리자로 로그인"}
        </Link>
      </div>
    );
  }
  return children;
}
