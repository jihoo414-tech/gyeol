"use client";

import Link from "next/link";
import { useRef } from "react";
import { useSession } from "@/components/session";
import { useAction } from "@/components/use-action";
import { useApiData } from "@/components/use-api-data";
import { api, ApiError } from "@/lib/client-api";
import { won } from "@/lib/format";
import type { BestPrice, PriceAlert, ProductOption } from "@/lib/types";

/** 고른 사이즈에 희망 가격을 겁니다. 가격은 쿠폰까지 써서 하나를 살 때를 기준으로 서버가 계산합니다. */
export function PriceAlertBox({
  productId,
  productPrice,
  selected,
}: {
  productId: number;
  productPrice: number;
  selected: ProductOption | undefined;
}) {
  const { member } = useSession();
  const { data: price, load: loadPrice } = useApiData<BestPrice>(
    member ? `/api/price-alerts/products/${productId}/price` : null,
    // 타임세일이 끝나 상품 가격이 바뀌면 내 구매가도 다시 받습니다.
    { reloadKey: productPrice },
  );
  const { data: alerts, load: loadAlerts } = useApiData<PriceAlert[]>(member ? "/api/price-alerts" : null);
  const { busy, result, run } = useAction();
  const input = useRef<HTMLInputElement>(null);
  const waiting = alerts?.find((alert) => alert.optionId === selected?.id && !alert.reachedAt);

  function submit() {
    void run(async () => {
      if (!selected) throw new ApiError(400, "사이즈를 먼저 선택해 주세요.");
      try {
        await api(`/api/price-alerts/${selected.id}`, "PUT", { targetPrice: Number(input.current?.value) });
        if (input.current) input.current.value = "";
        await loadAlerts();
      } catch (error) {
        // 그사이 가격이 바뀌었을 수 있어 지금 구매가를 다시 보여 줍니다.
        void loadPrice();
        throw error;
      }
    }, "희망 가격 알림을 신청했습니다.");
  }

  const cancel = (optionId: number) =>
    run(async () => {
      await api(`/api/price-alerts/${optionId}`, "DELETE");
      await loadAlerts();
    }, "희망 가격 알림을 취소했습니다.");

  return (
    <section aria-label="희망 가격 알림" className="mt-6 border-t border-line pt-6">
      <h2 className="font-semibold">희망 가격 알림</h2>
      <p className="mt-2 text-sm text-muted">
        고른 사이즈를 쿠폰까지 써서 희망 가격에 살 수 있게 되면 한 번 알려 드립니다.
      </p>
      {member && price && (
        <p className="mt-2 text-sm">
          지금 내 구매가 <span className="font-semibold">{won(price.price)}</span>
          {price.couponName && ` (쿠폰: ${price.couponName})`}
          {!price.received && (
            <>
              {" "}
              <Link href="/coupons" className="font-semibold text-cobalt underline underline-offset-4">
                쿠폰 받기
              </Link>
            </>
          )}
        </p>
      )}
      {selected && waiting && (
        <p className="mt-3 flex flex-wrap items-center gap-x-3 text-sm">
          <span>
            {selected.size} 사이즈가 <span className="font-semibold">{won(waiting.targetPrice)}</span> 이하가 되기를
            기다리는 중
          </span>
          <button type="button" className="text-btn" disabled={busy} onClick={() => cancel(selected.id)}>
            희망 가격 신청 취소
          </button>
        </p>
      )}
      <form
        className="mt-3 flex items-end gap-2"
        onSubmit={(event) => {
          event.preventDefault();
          submit();
        }}
      >
        <label className="min-w-0 flex-1 text-sm">
          희망 가격(원)
          <input ref={input} type="number" inputMode="numeric" min={10} required className="field" />
        </label>
        <button type="submit" className="btn shrink-0" disabled={busy}>
          {waiting ? "가격 바꾸기" : "알림 신청"}
        </button>
      </form>
      <p role="status" className={`mt-3 min-h-6 text-sm ${result?.ok ? "" : "text-alert"}`}>
        {result?.text}{" "}
        {result?.ok && (
          <Link href="/alerts" className="font-semibold text-cobalt underline underline-offset-4">
            알림 보기
          </Link>
        )}
      </p>
    </section>
  );
}
