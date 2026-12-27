"use client";

import Link from "next/link";
import type { ReactNode } from "react";
import { LoadState } from "@/components/member-data";
import { useSession } from "@/components/session";

/** 화면만 가립니다. 실제 권한은 서버가 /api/partner 요청마다 확인합니다. */
export function PartnerGate({ menu, children }: { menu: ReactNode; children: ReactNode }) {
  const { member } = useSession();
  if (member === undefined) return <LoadState error="" />;
  if (!member?.brand) {
    return (
      <div className="py-8">
        <p className="text-lg">브랜드 담당자만 볼 수 있는 화면입니다.</p>
        <p className="mt-2 text-muted">담당자가 되려면 상점 관리자에게 초대 링크를 받아 주세요.</p>
        <Link href={member ? "/" : "/login?next=/partner/orders"} className="btn mt-6">
          {member ? "홈으로 가기" : "로그인"}
        </Link>
      </div>
    );
  }
  return (
    <>
      <p className="mb-2 font-semibold">{member.brand.name}</p>
      {menu}
      {children}
    </>
  );
}
