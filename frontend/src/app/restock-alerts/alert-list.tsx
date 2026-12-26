"use client";

import Link from "next/link";
import { useEffect } from "react";
import { EmptyList } from "@/components/empty-list";
import { GarmentTile } from "@/components/garment";
import { LoadState, useMemberData } from "@/components/member-data";
import { useSession } from "@/components/session";
import { useAction } from "@/components/use-action";
import { api } from "@/lib/client-api";
import { koreanDateTime } from "@/lib/format";
import type { RestockAlert } from "@/lib/types";

function statusText(alert: RestockAlert) {
  if (!alert.restockedAt) return "재고를 기다리는 중";
  return alert.stock > 0 ? `재입고됨, 남은 수량 ${alert.stock}개` : "재입고됐지만 다시 품절";
}

export function AlertList() {
  const { data: alerts, error, load } = useMemberData<RestockAlert[]>("/api/restock-alerts");
  const { refreshAlerts } = useSession();
  const { busy, error: actionError, run } = useAction();

  // 화면에는 이번에 새로 온 표시를 남겨 두고, 서버에만 읽었다고 알립니다.
  useEffect(() => {
    const unread = alerts?.filter((alert) => alert.restockedAt && !alert.read).map((alert) => alert.optionId) ?? [];
    if (unread.length === 0) return;
    api("/api/restock-alerts/read", "POST", { optionIds: unread })
      .then(refreshAlerts)
      // 실패하면 읽지 않은 알림으로 남고, 다음에 열 때 다시 시도합니다.
      .catch(() => {});
  }, [alerts, refreshAlerts]);

  const change = (optionId: number, method: "PUT" | "DELETE") =>
    run(async () => {
      try {
        await api(`/api/restock-alerts/${optionId}`, method);
      } finally {
        await load();
      }
    });

  if (!alerts) return <LoadState error={error} />;
  if (alerts.length === 0) {
    return (
      <EmptyList
        text="신청한 재입고 알림이 없습니다."
        hint="상품 화면에서 품절된 사이즈를 고르면 신청할 수 있습니다."
      />
    );
  }
  return (
    <>
      <p role="alert" className="mt-4 min-h-6 text-alert">
        {actionError || error}
      </p>
      <ul className="mt-2 border-t border-ink">
        {alerts.map((alert) => {
          const { product, optionId, size, restockedAt } = alert;
          const name = `${product.name} ${size}`;
          return (
            <li key={optionId} className="flex items-center gap-4 border-b border-line py-5">
              <Link href={`/products/${product.id}`} className="group flex min-w-0 flex-1 items-center gap-4">
                <GarmentTile product={product} sizes="80px" className="aspect-[5/6] w-20 shrink-0" />
                <span className="min-w-0">
                  {restockedAt && !alert.read && (
                    <span className="mb-1 inline-block bg-citron px-1.5 text-sm font-semibold">새 알림</span>
                  )}
                  <span className="block text-sm text-muted">{product.brand}</span>
                  <span className="block underline-offset-4 group-hover:underline">
                    {product.name} / {size}
                  </span>
                  <span className={`mt-1 block text-sm ${restockedAt && alert.stock > 0 ? "font-semibold text-cobalt" : "text-muted"}`}>
                    {statusText(alert)}
                  </span>
                  {restockedAt && <span className="block text-sm text-muted">{koreanDateTime(restockedAt)}</span>}
                </span>
              </Link>
              <span className="flex shrink-0 flex-col items-end text-sm">
                {restockedAt && alert.stock === 0 && (
                  <button
                    type="button"
                    aria-label={`${name} 알림 다시 신청`}
                    disabled={busy}
                    onClick={() => change(optionId, "PUT")}
                    className="min-h-11 cursor-pointer font-semibold hover:text-cobalt"
                  >
                    다시 신청
                  </button>
                )}
                <button
                  type="button"
                  aria-label={`${name} ${restockedAt ? "알림 삭제" : "알림 신청 취소"}`}
                  disabled={busy}
                  onClick={() => change(optionId, "DELETE")}
                  className="min-h-11 cursor-pointer text-muted hover:text-cobalt"
                >
                  {restockedAt ? "삭제" : "신청 취소"}
                </button>
              </span>
            </li>
          );
        })}
      </ul>
    </>
  );
}
