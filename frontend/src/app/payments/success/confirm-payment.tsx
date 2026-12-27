"use client";

import Link from "next/link";
import { useRouter, useSearchParams } from "next/navigation";
import { useCallback, useEffect, useState, type ReactNode } from "react";
import { useSession } from "@/components/session";
import { api, ApiError, errorMessage, loginHref, needsLogin } from "@/lib/client-api";
import type { PaymentState } from "@/lib/types";

const POLL_MS = 2000;

type View = { kind: "waiting" | "delayed" } | { kind: "failed" | "unknown"; message: string };

/**
 * 결제창에서 인증을 마치고 돌아온 화면. 여기서 승인을 요청해야 실제로 결제됩니다.
 * 새로고침하거나 다시 시도해도 서버가 한 번만 승인합니다.
 */
export function ConfirmPayment() {
  const router = useRouter();
  const { refresh } = useSession();
  const params = useSearchParams();
  const paymentKey = params.get("paymentKey");
  const orderUid = params.get("orderId");
  const amount = Number(params.get("amount"));
  const [view, setView] = useState<View>({ kind: "waiting" });
  const [retries, setRetries] = useState(0);

  const show = useCallback(
    async (state: PaymentState) => {
      if (state.status === "PAID") {
        // 뒤로 가기로 이 화면에 돌아오지 않게 바꿔 끼웁니다.
        router.replace(`/orders/${state.orderId}`);
        await refresh();
      } else if (state.status === "FAILED") {
        setView({ kind: "failed", message: state.message ?? "결제가 승인되지 않았습니다." });
        await refresh();
      } else {
        setView({ kind: "delayed" });
      }
    },
    [router, refresh],
  );

  const handleError = useCallback(
    (error: unknown) => {
      if (needsLogin(error)) {
        router.replace(loginHref());
        return;
      }
      // 서버가 이유를 알려 준 4xx는 승인을 요청하기 전에 멈춘 것입니다. 나머지는 결제됐는지 알 수 없습니다.
      const stopped = error instanceof ApiError && error.status >= 400 && error.status < 500;
      setView({ kind: stopped ? "failed" : "unknown", message: errorMessage(error) });
    },
    [router],
  );

  useEffect(() => {
    let left = false;
    api<PaymentState>("/api/payments/confirm", "POST", { paymentKey, orderUid, amount }).then(
      (state) => {
        if (!left) void show(state);
      },
      (error) => {
        if (!left) handleError(error);
      },
    );
    return () => {
      left = true;
    };
  }, [paymentKey, orderUid, amount, retries, show, handleError]);

  const delayed = view.kind === "delayed";
  useEffect(() => {
    if (!delayed) return;
    const timer = setInterval(() => {
      // 잠깐 실패해도 다음 차례에 다시 물어봅니다.
      api<PaymentState>(`/api/payments/${orderUid}`).then(show, (error) => {
        if (needsLogin(error)) handleError(error);
      });
    }, POLL_MS);
    return () => clearInterval(timer);
  }, [delayed, orderUid, show, handleError]);

  if (view.kind === "failed") {
    return (
      <Result title="결제하지 못했습니다">
        <p role="alert">{view.message}</p>
        <p className="mt-2 text-muted">결제되지 않았고, 상품은 장바구니에 그대로 있습니다.</p>
        <Link href="/cart" className="btn mt-8">
          장바구니로 가기
        </Link>
      </Result>
    );
  }
  if (view.kind === "unknown") {
    return (
      <Result title="결제 결과를 확인하지 못했습니다">
        <p role="alert">{view.message}</p>
        <p className="mt-2 text-muted">다시 확인해도 두 번 결제되지 않습니다.</p>
        <button
          type="button"
          className="btn mt-8"
          onClick={() => {
            setView({ kind: "waiting" });
            setRetries((count) => count + 1);
          }}
        >
          다시 확인하기
        </button>
      </Result>
    );
  }
  return (
    <Result title="결제를 확인하고 있습니다">
      <p role="status">
        {delayed
          ? "결제사의 답이 늦어지고 있습니다. 이 화면을 닫아도 계속 확인하고, 결과는 주문 내역에 나옵니다."
          : "잠시만 기다려 주세요."}
      </p>
      {delayed && (
        <Link href="/orders" className="btn mt-8">
          주문 내역 보기
        </Link>
      )}
    </Result>
  );
}

function Result({ title, children }: { title: string; children: ReactNode }) {
  return (
    <>
      <h1 className="font-display text-4xl font-bold">{title}</h1>
      <div className="mt-6">{children}</div>
    </>
  );
}
