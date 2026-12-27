"use client";

import { useEffect, useSyncExternalStore } from "react";
import { useRouter } from "next/navigation";
import { koreanDateTime } from "@/lib/format";

/** 끝난 뒤에 다시 불러와도 서버가 아직 세일 중이라고 하면(브라우저 시계가 빠름) 이 간격으로 다시 확인합니다. */
const RECHECK_MS = 15_000;

// 한 화면에 세일 상품이 많아도 타이머는 하나만 돌립니다.
const listeners = new Set<() => void>();
let now = 0;
let timer: ReturnType<typeof setInterval> | undefined;

function subscribe(listener: () => void) {
  if (listeners.size === 0) {
    now = Date.now();
    timer = setInterval(() => {
      now = Date.now();
      listeners.forEach((notify) => notify());
    }, 1000);
  }
  listeners.add(listener);
  return () => {
    listeners.delete(listener);
    if (listeners.size === 0) clearInterval(timer);
  };
}

/** 1초마다 바뀌는 지금 시각. 서버가 그린 화면과 어긋나지 않게 처음 그릴 때는 null입니다. */
const useNow = () => useSyncExternalStore<number | null>(subscribe, () => now || null, () => null);

/** 예: 2일 3시간 남음, 01:02:03 남음 */
function timeLeft(ms: number) {
  const seconds = Math.ceil(ms / 1000);
  const days = Math.floor(seconds / 86_400);
  const hours = Math.floor((seconds % 86_400) / 3600);
  if (days > 0) return `${days}일 ${hours}시간 남음`;
  const pad = (value: number) => String(value).padStart(2, "0");
  return `${pad(hours)}:${pad(Math.floor((seconds % 3600) / 60))}:${pad(seconds % 60)} 남음`;
}

/**
 * 타임세일이 끝날 때까지 남은 시간. onEnd를 넘기면 끝났을 때 불러 화면의 가격을 새로 받게 합니다.
 * 표시일 뿐이고 실제 가격은 주문할 때 서버가 정합니다. onEnd는 바뀌지 않는 함수여야 합니다.
 */
export function TimeSaleLabel({ endsAt, onEnd, className = "" }: { endsAt: string; onEnd?: () => void; className?: string }) {
  const current = useNow();
  const left = current === null ? null : Date.parse(endsAt) - current;
  const ended = left !== null && left <= 0;

  useEffect(() => {
    if (!ended || !onEnd) return;
    onEnd();
    const recheck = setInterval(onEnd, RECHECK_MS);
    return () => clearInterval(recheck);
  }, [ended, onEnd]);

  return (
    <p className={`text-sm font-semibold text-alert ${className}`}>
      {ended ? (
        "타임세일이 끝났습니다"
      ) : (
        <>
          타임세일{" "}
          <span className="tabular-nums">{left === null ? `${koreanDateTime(endsAt)}까지` : timeLeft(left)}</span>
        </>
      )}
    </p>
  );
}

/** 상품 화면용. 세일이 끝나면 화면을 새로 받아 평소 가격으로 바꿉니다. */
export function ProductTimeSale({ endsAt }: { endsAt: string }) {
  const { refresh } = useRouter();
  return (
    <div className="mt-3 border border-line bg-white p-3">
      <TimeSaleLabel endsAt={endsAt} onEnd={refresh} />
      <p className="mt-1 text-sm text-muted">{koreanDateTime(endsAt)}까지 이 가격으로 살 수 있습니다.</p>
    </div>
  );
}
