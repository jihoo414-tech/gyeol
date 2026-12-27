"use client";

import Link from "next/link";
import { useRouter, useSearchParams } from "next/navigation";
import { ErrorText } from "@/components/error-text";
import { LoadState, useMemberData } from "@/components/member-data";
import { useSession } from "@/components/session";
import { useAction } from "@/components/use-action";
import { api } from "@/lib/client-api";
import type { ManagedBrand } from "@/lib/types";

/** 로그인하지 않았으면 로그인 화면을 거쳐 이 주소로 돌아옵니다. */
export function JoinBrand() {
  const code = useSearchParams().get("code") ?? "";
  const url = `/api/partner/invites/${encodeURIComponent(code || "none")}`;
  const { data: brand, error } = useMemberData<ManagedBrand>(url);
  const { member, refresh } = useSession();
  const router = useRouter();
  const { busy, error: joinError, run } = useAction();

  if (!brand) return <LoadState error={error} />;

  if (member?.brand) {
    return (
      <div className="py-8">
        <p className="text-lg">
          이미 {member.brand.name} 담당자입니다. 한 계정은 한 브랜드만 맡을 수 있으니, 다른 계정으로 로그인해 주세요.
        </p>
        <Link href="/partner/orders" className="btn mt-6">
          브랜드 관리로 가기
        </Link>
      </div>
    );
  }

  return (
    <div className="max-w-xl">
      <h1 className="font-display text-4xl font-bold">{brand.name} 담당자 초대</h1>
      <p className="mt-4">
        수락하면 {member?.email} 계정으로 {brand.name}의 상품, 주문, 반품, 매출을 관리할 수 있습니다. 주문한 고객의 이름과
        연락처, 주소도 보게 됩니다.
      </p>
      <p className="mt-2 text-sm text-muted">이 링크는 한 번만 쓸 수 있습니다. 다른 계정으로 관리하려면 먼저 로그아웃해 주세요.</p>
      <button
        type="button"
        className="btn mt-8"
        disabled={busy}
        onClick={() =>
          run(async () => {
            await api(`${url}/accept`, "POST");
            await refresh();
            router.replace("/partner/products");
          })
        }
      >
        담당자 되기
      </button>
      <ErrorText className="mt-4">{joinError}</ErrorText>
    </div>
  );
}
