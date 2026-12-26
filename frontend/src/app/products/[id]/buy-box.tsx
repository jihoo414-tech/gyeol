"use client";

import Link from "next/link";
import { useRouter } from "next/navigation";
import { useEffect, useState } from "react";
import { useSession } from "@/components/session";
import { api, ApiError, errorMessage } from "@/lib/client-api";
import { orderDate, type ProductOption, type Release } from "@/lib/types";

type Props = { productId: number; options: ProductOption[]; release: Release | null };

/** 화면을 열어 둔 채 발매 시각이 되면 새로고침하지 않아도 true로 바뀝니다. 실제 판매 시각은 서버가 지킵니다. */
function useOpened(release: Release | null) {
  const [passed, setPassed] = useState(false);
  const opensAt = release && !release.opened ? release.opensAt : null;
  useEffect(() => {
    if (!opensAt) return;
    const timer = setInterval(() => {
      if (Date.now() < Date.parse(opensAt)) return;
      setPassed(true);
      clearInterval(timer);
    }, 500);
    return () => clearInterval(timer);
  }, [opensAt]);
  return opensAt === null || passed;
}

export function BuyBox({ productId, options, release }: Props) {
  const router = useRouter();
  const { refresh } = useSession();
  const [optionId, setOptionId] = useState<number | null>(options.length === 1 ? options[0].id : null);
  const [busy, setBusy] = useState(false);
  const [result, setResult] = useState<{ ok: boolean; text: string } | null>(null);
  const selected = options.find((o) => o.id === optionId);
  const opened = useOpened(release);
  const soldOut = options.every((o) => o.stock === 0);

  async function add() {
    if (!selected) {
      setResult({ ok: false, text: "사이즈를 먼저 선택해 주세요." });
      return;
    }
    setBusy(true);
    setResult(null);
    try {
      await api("/api/cart", "POST", { optionId: selected.id, quantity: 1 });
      setResult({ ok: true, text: "장바구니에 담았습니다." });
      await refresh();
    } catch (error) {
      if (error instanceof ApiError && error.status === 401) {
        router.push(`/login?next=/products/${productId}`);
      } else {
        setResult({ ok: false, text: errorMessage(error) });
      }
    } finally {
      setBusy(false);
    }
  }

  return (
    <div className="mt-8 border-t border-line pt-6">
      <fieldset>
        <legend className="mb-3 font-semibold">사이즈</legend>
        <div className="flex flex-wrap gap-2">
          {options.map((option) => (
            <label
              key={option.id}
              className="grid min-h-12 min-w-16 cursor-pointer place-items-center border border-line bg-white px-3 has-checked:border-ink has-checked:bg-ink has-checked:text-white has-focus-visible:outline-2 has-focus-visible:outline-offset-2 has-focus-visible:outline-cobalt has-disabled:cursor-not-allowed has-disabled:bg-transparent has-disabled:text-muted"
            >
              <input
                type="radio"
                name="size"
                className="sr-only"
                disabled={option.stock === 0}
                checked={option.id === optionId}
                onChange={() => {
                  setOptionId(option.id);
                  setResult(null);
                }}
              />
              <span className={option.stock === 0 ? "line-through" : ""}>
                {option.size}
                {option.stock === 0 && <span className="sr-only"> 품절</span>}
              </span>
            </label>
          ))}
        </div>
      </fieldset>
      <p className="mt-3 min-h-5 text-sm text-muted">
        {selected && selected.stock > 0 && `남은 수량 ${selected.stock}개`}
      </p>
      {release && (
        <p className="mt-3 border border-line bg-white p-3">
          <span className="font-semibold text-cobalt">한정 발매</span> {orderDate(release.opensAt)}부터, 한 사람당{" "}
          {release.limitPerMember}개
        </p>
      )}
      <button type="button" className="btn mt-6 w-full" onClick={add} disabled={busy || soldOut || !opened}>
        {soldOut ? "품절" : !opened ? "발매 전" : busy ? "담는 중" : "장바구니 담기"}
      </button>
      <p role="status" className={`mt-3 min-h-6 ${result?.ok ? "" : "text-alert"}`}>
        {result?.text}{" "}
        {result?.ok && (
          <Link href="/cart" className="font-semibold text-cobalt underline underline-offset-4">
            장바구니 보기
          </Link>
        )}
      </p>
    </div>
  );
}
