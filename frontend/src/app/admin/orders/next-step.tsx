"use client";

import type { useAction } from "@/components/use-action";
import { api } from "@/lib/client-api";
import { ORDER_STATUS, type OrderStatus } from "@/lib/types";

export const STATUS_FILTERS: { value: OrderStatus | ""; label: string }[] = [
  { value: "", label: "전체" },
  ...(Object.keys(ORDER_STATUS) as OrderStatus[]).map((value) => ({ value, label: ORDER_STATUS[value] })),
];

/** 상태마다 누를 수 있는 다음 단계. 없는 상태는 더 바꿀 수 없습니다. */
const NEXT: Partial<Record<OrderStatus, { status: OrderStatus; label: string }>> = {
  PAID: { status: "PREPARING", label: "배송 준비 시작" },
  PREPARING: { status: "SHIPPING", label: "배송 시작" },
  SHIPPING: { status: "DELIVERED", label: "배송 완료" },
};

/** 상태를 바꾸는 주소(url)에 다음 단계를 보냅니다. */
export function NextStepButton({
  url,
  status,
  action: { busy, run },
  reload,
}: {
  url: string;
  status: OrderStatus;
  action: ReturnType<typeof useAction>;
  reload: () => Promise<void>;
}) {
  const next = NEXT[status];
  if (!next) return null;
  return (
    <button
      type="button"
      className="btn"
      disabled={busy}
      onClick={() =>
        run(async () => {
          try {
            await api(url, "PUT", { status: next.status });
          } finally {
            // 고객이 먼저 취소했을 수도 있으니 실패해도 목록을 새로 읽습니다.
            await reload();
          }
        })
      }
    >
      {next.label}
    </button>
  );
}
