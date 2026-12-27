"use client";

import { useSearchParams } from "next/navigation";
import { isCanceled } from "@/lib/toss";

/** 주소에 담겨 온 문구는 누구나 바꿀 수 있어 그대로 보여 주지 않고, 코드만 봅니다. */
export function FailReason() {
  const code = useSearchParams().get("code");
  return (
    <p role="alert" className="mt-6">
      {isCanceled(code)
        ? "결제를 취소했습니다."
        : code === "REJECT_CARD_COMPANY"
          ? "카드사가 결제를 거절했습니다. 다른 카드로 시도해 주세요."
          : "결제하는 중에 문제가 생겼습니다. 다시 시도해 주세요."}
    </p>
  );
}
