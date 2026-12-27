import type { Metadata } from "next";
import { Suspense } from "react";
import { LoadState } from "@/components/member-data";
import { JoinBrand } from "./join-brand";

export const metadata: Metadata = {
  title: "브랜드 담당자 초대",
  // 초대 코드가 주소에 있으므로 다른 사이트로 넘기지 않습니다.
  referrer: "no-referrer",
  robots: { index: false },
};

export default function JoinPage() {
  return (
    <Suspense fallback={<LoadState error="" />}>
      <JoinBrand />
    </Suspense>
  );
}
