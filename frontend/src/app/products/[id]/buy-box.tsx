"use client";

import Link from "next/link";
import { useRouter } from "next/navigation";
import { useEffect, useState } from "react";
import { QueueStatus } from "@/components/queue-status";
import { useSession } from "@/components/session";
import type { ActionResult } from "@/components/use-action";
import { LEFT_QUEUE, useQueue } from "@/components/use-queue";
import { api, ApiError, errorMessage, loginHref, needsLogin } from "@/lib/client-api";
import { koreanDateTime, koreanTime } from "@/lib/format";
import type { ProductOption, Release, RestockAlert } from "@/lib/types";
import { PriceAlertBox } from "./price-alert-box";

type Props = { productId: number; productPrice: number; options: ProductOption[]; release: Release | null };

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

export function BuyBox({ productId, productPrice, options, release }: Props) {
  const router = useRouter();
  const { member, refresh } = useSession();
  const memberId = member?.id;
  const [optionId, setOptionId] = useState<number | null>(options.length === 1 ? options[0].id : null);
  const [busy, setBusy] = useState(false);
  const queue = useQueue();
  const [result, setResult] = useState<(ActionResult & { link?: { href: string; label: string } }) | null>(null);
  const [waitingIds, setWaitingIds] = useState<ReadonlySet<number>>(new Set());
  const selected = options.find((o) => o.id === optionId);
  const opened = useOpened(release);
  const soldOut = selected?.stock === 0;
  const hasSoldOut = options.some((o) => o.stock === 0);
  const waiting = soldOut && waitingIds.has(selected.id);

  useEffect(() => {
    if (!memberId || !hasSoldOut) return;
    let ignore = false;
    api<RestockAlert[]>("/api/restock-alerts")
      .then((alerts) => {
        if (!ignore) setWaitingIds(new Set(alerts.filter((a) => !a.restockedAt).map((a) => a.optionId)));
      })
      // 신청 여부를 몰라도 다시 신청하면 그대로 유지되므로 신청 버튼을 보여 줍니다.
      .catch(() => {});
    return () => {
      ignore = true;
    };
  }, [memberId, hasSoldOut]);

  async function run(action: () => Promise<void>) {
    setBusy(true);
    setResult(null);
    try {
      await action();
    } catch (error) {
      if (error === LEFT_QUEUE) return;
      if (needsLogin(error)) router.push(loginHref());
      else setResult({ ok: false, text: errorMessage(error) });
    } finally {
      setBusy(false);
    }
  }

  const toggleAlert = (option: ProductOption) =>
    run(async () => {
      try {
        await api(`/api/restock-alerts/${option.id}`, waiting ? "DELETE" : "PUT");
      } catch (error) {
        // 그사이 재고가 들어왔다면 바로 살 수 있게 재고를 다시 받습니다.
        if (error instanceof ApiError && error.status === 409) router.refresh();
        throw error;
      }
      setWaitingIds((current) => {
        const next = new Set(current);
        if (waiting) next.delete(option.id);
        else next.add(option.id);
        return next;
      });
      setResult(
        waiting
          ? { ok: true, text: "재입고 알림 신청을 취소했습니다." }
          : {
              ok: true,
              text: `${option.size} 사이즈가 들어오면 알려 드리겠습니다.`,
              link: { href: "/alerts", label: "알림 보기" },
            },
      );
    });

  function add() {
    if (!selected) {
      setResult({ ok: false, text: "사이즈를 먼저 선택해 주세요." });
      return;
    }
    void run(async () => {
      const place = release && (await queue.enter(productId));
      if (place?.status === "SOLD_OUT") {
        router.refresh();
        setResult({ ok: false, text: "준비한 수량이 모두 팔렸습니다." });
        return;
      }
      await api("/api/cart", "POST", { optionId: selected.id, quantity: 1 });
      const text = place?.expiresAt
        ? `장바구니에 담았습니다. ${koreanTime(place.expiresAt)}까지 주문해 주세요. 지나면 다시 줄을 서야 합니다.`
        : "장바구니에 담았습니다.";
      setResult({ ok: true, text, link: { href: "/cart", label: "장바구니 보기" } });
      await refresh();
    });
  }

  return (
    <div className="mt-8 border-t border-line pt-6">
      <fieldset disabled={queue.waiting !== null}>
        <legend className="mb-3 font-semibold">사이즈</legend>
        <div className="flex flex-wrap gap-2">
          {options.map((option) => (
            <label
              key={option.id}
              className={`grid min-h-12 min-w-16 cursor-pointer place-items-center border border-line px-3 has-checked:border-ink has-checked:bg-ink has-checked:text-white has-focus-visible:outline-2 has-focus-visible:outline-offset-2 has-focus-visible:outline-cobalt${option.stock === 0 ? " bg-transparent text-muted" : " bg-white"}`}
            >
              <input
                type="radio"
                name="size"
                className="sr-only"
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
        {selected
          ? soldOut
            ? "품절된 사이즈입니다. 재고가 들어오면 알려 드립니다."
            : `남은 수량 ${selected.stock}개`
          : hasSoldOut && "품절된 사이즈를 고르면 재입고 알림을 신청할 수 있습니다."}
      </p>
      {release && (
        <p className="mt-3 border border-line bg-white p-3">
          <span className="font-semibold text-cobalt">한정 발매</span> {koreanDateTime(release.opensAt)}부터, 한 사람당{" "}
          {release.limitPerMember}개
        </p>
      )}
      {soldOut ? (
        <button type="button" className="btn mt-6 w-full" onClick={() => toggleAlert(selected)} disabled={busy}>
          {waiting ? "재입고 알림 신청 취소" : "재입고 알림 신청"}
        </button>
      ) : (
        <button type="button" className="btn mt-6 w-full" onClick={add} disabled={busy || !opened}>
          {!opened ? "발매 전" : queue.waiting ? "순서를 기다리는 중" : busy ? "담는 중" : "장바구니 담기"}
        </button>
      )}
      <QueueStatus waiting={queue.waiting} onLeave={queue.leave} />
      <p role="status" className={`mt-3 min-h-6 ${result?.ok ? "" : "text-alert"}`}>
        {result?.text}{" "}
        {result?.link && (
          <Link href={result.link.href} className="font-semibold text-cobalt underline underline-offset-4">
            {result.link.label}
          </Link>
        )}
      </p>
      <PriceAlertBox productId={productId} productPrice={productPrice} selected={selected} />
    </div>
  );
}
