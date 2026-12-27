"use client";

import { LoadState, useMemberData } from "@/components/member-data";
import { TimeSaleLabel } from "@/components/time-sale";
import { useAction } from "@/components/use-action";
import { api } from "@/lib/client-api";
import { koreanDateTime, won } from "@/lib/format";
import type { PriceAlert } from "@/lib/types";
import { AlertRow, useMarkRead } from "./alert-row";

const PATH = "/api/price-alerts";
const reached = (alert: PriceAlert) => alert.reachedAt !== null;

export function PriceList() {
  const { data: alerts, error, load } = useMemberData<PriceAlert[]>(PATH);
  const { busy, error: actionError, run } = useAction();
  useMarkRead(PATH, alerts, reached);

  const remove = (optionId: number) =>
    run(async () => {
      try {
        await api(`${PATH}/${optionId}`, "DELETE");
      } finally {
        await load();
      }
    });

  if (!alerts) return <LoadState error={error} />;
  if (alerts.length === 0) {
    return (
      <p className="mt-4 text-muted">
        신청한 희망 가격 알림이 없습니다. 상품 화면에서 사이즈를 고르고 희망 가격을 적으면 신청할 수 있습니다.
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
          const { optionId, product, size, stock, targetPrice, price, reachedAt, reachedPrice } = alert;
          const available = stock > 0 && price.price <= targetPrice;
          return (
            <AlertRow
              key={optionId}
              alert={alert}
              arrived={reached(alert)}
              actions={
                <button
                  type="button"
                  aria-label={`${product.name} ${size} 희망 가격 ${reachedAt ? "알림 삭제" : "신청 취소"}`}
                  disabled={busy}
                  onClick={() => remove(optionId)}
                  className="min-h-11 cursor-pointer text-muted hover:text-cobalt"
                >
                  {reachedAt ? "삭제" : "신청 취소"}
                </button>
              }
            >
              {reachedAt && reachedPrice !== null && (
                <span className="mt-1 block text-sm">
                  {won(reachedPrice)}이 됐습니다 <span className="text-muted">{koreanDateTime(reachedAt)}</span>
                </span>
              )}
              <span className={`mt-1 block text-sm ${reachedAt && available ? "font-semibold text-cobalt" : "text-muted"}`}>
                희망 {won(targetPrice)}, 지금 구매가 {won(price.price)}
                {stock === 0 && " (품절)"}
              </span>
              {product.timeSale && <TimeSaleLabel endsAt={product.timeSale.endsAt} onEnd={load} />}
              {price.couponName && (
                <span className="block text-sm text-muted">
                  쿠폰: {price.couponName}
                  {!price.received && " (아직 받지 않음)"}
                </span>
              )}
            </AlertRow>
          );
        })}
      </ul>
    </>
  );
}
