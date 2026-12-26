"use client";

import { useState, type FormEvent } from "react";
import { CouponInfo } from "@/components/coupon-info";
import { LoadState, useMemberData } from "@/components/member-data";
import { useAction } from "@/components/use-action";
import { api } from "@/lib/client-api";
import { fromKoreanInput } from "@/lib/format";
import type { AdminCoupon } from "@/lib/types";
import { ResultText } from "../result-text";

export function CouponAdmin() {
  const { data: coupons, error, load } = useMemberData<AdminCoupon[]>("/api/admin/coupons");
  const create = useAction();
  const stop = useAction();
  const [percent, setPercent] = useState(false);

  function submit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    const form = event.currentTarget;
    const data = new FormData(form);
    const max = data.get("maxDiscountPrice");
    void create.run(async () => {
      await api("/api/admin/coupons", "POST", {
        name: data.get("name"),
        discountType: data.get("discountType"),
        discountValue: Number(data.get("discountValue")),
        minOrderPrice: Number(data.get("minOrderPrice")),
        maxDiscountPrice: max ? Number(max) : null,
        totalQuantity: Number(data.get("totalQuantity")),
        minGrade: data.get("minGrade"),
        // 화면의 다른 날짜와 같이 한국 시간으로 받습니다.
        expiresAt: fromKoreanInput(data.get("expiresAt")),
      });
      form.reset();
      setPercent(false);
      await load();
    }, "쿠폰을 발행했습니다.");
  }

  return (
    <>
      <h1 className="font-display text-4xl font-bold">쿠폰 관리</h1>
      <form onSubmit={submit} className="mt-8 max-w-2xl">
        <h2 className="font-display text-2xl font-bold">쿠폰 발행</h2>
        <div className="mt-4 grid gap-5 sm:grid-cols-2">
          <label className="block sm:col-span-2">
            쿠폰 이름
            <input name="name" required maxLength={50} className="field" />
          </label>
          <label className="block">
            할인 방식
            <select
              name="discountType"
              value={percent ? "PERCENT" : "FIXED"}
              onChange={(event) => setPercent(event.target.value === "PERCENT")}
              className="field"
            >
              <option value="FIXED">정액(원)</option>
              <option value="PERCENT">정률(%)</option>
            </select>
          </label>
          <label className="block">
            {percent ? "할인율(%)" : "할인 금액(원)"}
            <input
              name="discountValue"
              type="number"
              required
              min={1}
              max={percent ? 100 : 100000000}
              className="field"
            />
          </label>
          <label className="block">
            최소 주문 금액(원)
            <input
              name="minOrderPrice"
              type="number"
              required
              min={0}
              max={100000000}
              defaultValue={0}
              className="field"
            />
          </label>
          {percent && (
            <label className="block">
              최대 할인 금액(원, 선택)
              <input name="maxDiscountPrice" type="number" min={1} max={100000000} className="field" />
            </label>
          )}
          <label className="block">
            수량(장)
            <input name="totalQuantity" type="number" required min={1} max={1000000} className="field" />
          </label>
          <label className="block">
            받을 수 있는 회원
            <select name="minGrade" className="field">
              <option value="BRONZE">모든 회원</option>
              <option value="SILVER">실버 등급부터</option>
              <option value="GOLD">골드 등급부터</option>
              <option value="PLATINUM">플래티넘 등급만</option>
            </select>
          </label>
          <label className="block">
            만료 시각(한국 시간)
            <input name="expiresAt" type="datetime-local" required className="field" />
          </label>
        </div>
        <button className="btn mt-6" disabled={create.busy}>
          발행하기
        </button>
        <ResultText result={create.result} />
      </form>

      <section className="mt-10">
        <h2 className="font-display text-2xl font-bold">발행한 쿠폰</h2>
        {stop.result?.ok === false && <ResultText result={stop.result} />}
        {!coupons ? (
          <LoadState error={error} />
        ) : (
          <ul className="mt-4 border-t border-ink">
            {coupons.map(({ coupon, totalQuantity, issuedQuantity, expired }) => {
              const ended = expired || issuedQuantity >= totalQuantity;
              return (
                <li key={coupon.id} className="flex items-center gap-4 border-b border-line py-5">
                  <CouponInfo coupon={coupon} />
                  <div className="shrink-0 text-right text-sm">
                    <p className="tabular-nums">
                      {issuedQuantity} / {totalQuantity}장 발급
                    </p>
                    {ended ? (
                      <p className="text-muted">{expired ? "기간 만료" : "발급 종료"}</p>
                    ) : (
                      <button
                        type="button"
                        aria-label={`${coupon.name} 발급 중지`}
                        disabled={stop.busy}
                        onClick={() => {
                          if (!window.confirm("더 이상 나눠 주지 않습니다. 이미 받은 쿠폰은 그대로 쓸 수 있습니다.")) return;
                          void stop.run(async () => {
                            await api(`/api/admin/coupons/${coupon.id}/stop`, "POST");
                            await load();
                          });
                        }}
                        className="min-h-11 cursor-pointer text-muted underline underline-offset-4 hover:text-alert"
                      >
                        발급 중지
                      </button>
                    )}
                  </div>
                </li>
              );
            })}
          </ul>
        )}
      </section>
    </>
  );
}
