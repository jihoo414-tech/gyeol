"use client";

import type { FormEvent } from "react";
import { useManageArea } from "@/components/manage-area";
import { useAction } from "@/components/use-action";
import { api } from "@/lib/client-api";
import { fromKoreanInput, koreanDateTime, toKoreanInput, won } from "@/lib/format";
import { timeSaleStatus, type AdminTimeSale } from "@/lib/types";
import { ResultText } from "../../result-text";

type Props = { url: string; timeSale: AdminTimeSale | null; onChange: () => Promise<void> };

/** 관리자만 정하고, 브랜드 담당자는 보기만 합니다. */
export function TimeSaleEditor({ url, timeSale, onChange }: Props) {
  const area = useManageArea();
  const { busy, result, run } = useAction();
  // 끝난 세일을 고치는 것이 아니라 새로 정합니다.
  const current = timeSale && !timeSale.ended ? timeSale : null;

  function save(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    const form = new FormData(event.currentTarget);
    void run(async () => {
      await api(url, "PUT", {
        discountRate: Number(form.get("timeSaleRate")),
        startsAt: fromKoreanInput(form.get("startsAt")),
        endsAt: fromKoreanInput(form.get("endsAt")),
      });
      await onChange();
    }, "타임세일을 저장했습니다.");
  }

  function remove() {
    if (!window.confirm(current?.active ? "타임세일을 지금 끝내고 평소 가격으로 팝니다." : "타임세일을 취소합니다.")) return;
    void run(async () => {
      await api(url, "DELETE");
      await onChange();
    }, "타임세일을 없앴습니다.");
  }

  return (
    <section aria-labelledby="time-sale-title" className="mt-10 max-w-2xl">
      <h2 id="time-sale-title" className="font-display text-2xl font-bold">
        타임세일
      </h2>
      {timeSale && (
        <p className="mt-2">
          <span className={`font-semibold ${timeSale.active ? "text-alert" : ""}`}>{timeSaleStatus(timeSale)}</span>{" "}
          {timeSale.discountRate}% 할인 {won(timeSale.price)}, {koreanDateTime(timeSale.startsAt)} ~{" "}
          {koreanDateTime(timeSale.endsAt)}
        </p>
      )}
      {area === "/partner" ? (
        <p className="mt-2 text-sm text-muted">
          {!timeSale && "정한 타임세일이 없습니다. "}타임세일은 관리자가 정합니다.
        </p>
      ) : (
        <>
          <p className="mt-2 text-sm text-muted">
            정한 시간에만 평소 할인율 대신 이 할인율을 정가에 적용합니다. 시각이 되면 저절로 시작하고 끝나며, 지난 시각을
            시작으로 넣으면 바로 시작합니다.
          </p>
          {/* 저장하거나 없애면 입력 칸을 새 값으로 다시 그립니다. */}
          <form
            key={current ? `${current.discountRate}/${current.startsAt}/${current.endsAt}` : "none"}
            onSubmit={save}
          >
            <div className="mt-3 grid gap-5 sm:grid-cols-2">
              <label className="block sm:col-span-2">
                타임세일 할인율(%)
                <input
                  name="timeSaleRate"
                  type="number"
                  required
                  min={1}
                  max={90}
                  defaultValue={current?.discountRate}
                  className="field"
                />
              </label>
              <label className="block">
                시작(한국 시간)
                <input
                  name="startsAt"
                  type="datetime-local"
                  required
                  max="9999-12-31T00:00"
                  defaultValue={current ? toKoreanInput(current.startsAt) : undefined}
                  className="field"
                />
              </label>
              <label className="block">
                종료(한국 시간)
                <input
                  name="endsAt"
                  type="datetime-local"
                  required
                  max="9999-12-31T00:00"
                  defaultValue={current ? toKoreanInput(current.endsAt) : undefined}
                  className="field"
                />
              </label>
            </div>
            <div className="mt-6 flex items-center gap-6">
              <button className="btn" disabled={busy}>
                {current ? "타임세일 바꾸기" : "타임세일 정하기"}
              </button>
              {current && (
                <button
                  type="button"
                  disabled={busy}
                  onClick={remove}
                  className="min-h-11 cursor-pointer underline underline-offset-4 hover:text-alert"
                >
                  {current.active ? "지금 끝내기" : "타임세일 취소"}
                </button>
              )}
            </div>
          </form>
          <ResultText result={result} />
        </>
      )}
    </section>
  );
}
