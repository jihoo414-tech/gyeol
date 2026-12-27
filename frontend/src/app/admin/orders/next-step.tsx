"use client";

import { useManageArea } from "@/components/manage-area";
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

/** 한 브랜드의 배송을 다음 단계로 넘깁니다. brand를 넘기면 어느 브랜드의 버튼인지 이름에 넣습니다. */
export function NextStepButton({
  shipment,
  brand,
  action: { busy, run },
  reload,
}: {
  shipment: { id: number; status: OrderStatus };
  brand?: string;
  action: ReturnType<typeof useAction>;
  reload: () => Promise<void>;
}) {
  const area = useManageArea();
  const next = NEXT[shipment.status];
  if (!next) return null;
  return (
    <button
      type="button"
      className="btn"
      aria-label={brand && `${brand} ${next.label}`}
      disabled={busy}
      onClick={() =>
        run(async () => {
          try {
            await api(`/api${area}/shipments/${shipment.id}/status`, "PUT", { status: next.status });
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
