"use client";

import { LoadState, useMemberData } from "@/components/member-data";
import { useAction } from "@/components/use-action";
import { api } from "@/lib/client-api";
import { koreanDateTime } from "@/lib/format";
import type { RestockAlert } from "@/lib/types";
import { AlertRow, useMarkRead } from "./alert-row";

const PATH = "/api/restock-alerts";
const restocked = (alert: RestockAlert) => alert.restockedAt !== null;

function statusText(alert: RestockAlert) {
  if (!alert.restockedAt) return "재고를 기다리는 중";
  return alert.stock > 0 ? `재입고됨, 남은 수량 ${alert.stock}개` : "재입고됐지만 다시 품절";
}

export function RestockList() {
  const { data: alerts, error, load } = useMemberData<RestockAlert[]>(PATH);
  const { busy, error: actionError, run } = useAction();
  useMarkRead(PATH, alerts, restocked);

  const change = (optionId: number, method: "PUT" | "DELETE") =>
    run(async () => {
      try {
        await api(`${PATH}/${optionId}`, method);
      } finally {
        await load();
      }
    });

  if (!alerts) return <LoadState error={error} />;
  if (alerts.length === 0) {
    return (
      <p className="mt-4 text-muted">
        신청한 재입고 알림이 없습니다. 상품 화면에서 품절된 사이즈를 고르면 신청할 수 있습니다.
      </p>
    );
  }
  return (
    <>
      <p role="alert" className="mt-2 min-h-6 text-alert">
        {actionError || error}
      </p>
      <ul className="mt-2 border-t border-ink">
        {alerts.map((alert) => {
          const { product, optionId, size, restockedAt } = alert;
          const name = `${product.name} ${size}`;
          return (
            <AlertRow
              key={optionId}
              alert={alert}
              arrived={restocked(alert)}
              actions={
                <>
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
                </>
              }
            >
              <span
                className={`mt-1 block text-sm ${restockedAt && alert.stock > 0 ? "font-semibold text-cobalt" : "text-muted"}`}
              >
                {statusText(alert)}
              </span>
              {restockedAt && <span className="block text-sm text-muted">{koreanDateTime(restockedAt)}</span>}
            </AlertRow>
          );
        })}
      </ul>
    </>
  );
}
