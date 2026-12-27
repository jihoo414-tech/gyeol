"use client";

import { useEffect, useRef, useState } from "react";
import { api, ApiError } from "@/lib/client-api";
import type { QueuePlace } from "@/lib/types";

type Waiting = { productId: number; ticket: string; ahead: number; pollAfterMs: number };
type Pending = { resolve: (place: QueuePlace) => void; reject: (reason: unknown) => void };

/** 기다리던 회원이 직접 줄에서 나갔을 때 enter가 던지는 값 */
export const LEFT_QUEUE = Symbol("줄에서 나감");

/**
 * 한정 발매 상품의 줄을 서고 차례가 될 때까지 기다립니다.
 * 다른 화면으로 옮기면 확인을 멈추고, 자리가 없어지기 전에 돌아오면 이어서 기다립니다.
 */
export function useQueue() {
  const [waiting, setWaiting] = useState<Waiting | null>(null);
  const pending = useRef<Pending | null>(null);

  /** 입장하거나 모두 팔리면 끝납니다. 자리를 오래 비워 줄에서 빠졌으면 ApiError를 던집니다. */
  async function enter(productId: number): Promise<QueuePlace> {
    const place = await api<QueuePlace>(`/api/queue/${productId}`, "POST");
    const { status, ticket, ahead, pollAfterMs } = place;
    if (status !== "WAITING" || ticket === null) return place;
    return new Promise((resolve, reject) => {
      pending.current = { resolve, reject };
      setWaiting({ productId, ticket, ahead, pollAfterMs });
    });
  }

  function leave() {
    if (!waiting) return;
    // 알리지 못해도 순서를 확인하지 않으면 줄에서 저절로 빠집니다.
    api(`/api/queue/${waiting.productId}`, "DELETE").catch(() => {});
    setWaiting(null);
    pending.current?.reject(LEFT_QUEUE);
  }

  useEffect(() => {
    if (!waiting) return;
    let ignore = false;
    const timer = setTimeout(async () => {
      try {
        const place = await api<QueuePlace>(`/api/queue/${waiting.productId}/tickets/${waiting.ticket}`);
        if (ignore) return;
        if (place.status === "WAITING") {
          setWaiting({ ...waiting, ahead: place.ahead, pollAfterMs: place.pollAfterMs });
          return;
        }
        setWaiting(null);
        pending.current?.resolve(place);
      } catch (error) {
        if (ignore) return;
        if (error instanceof ApiError && error.status === 404) {
          setWaiting(null);
          pending.current?.reject(error);
        } else {
          // 잠깐 끊긴 것이면 자리는 남아 있으므로 같은 간격으로 다시 확인합니다.
          setWaiting({ ...waiting });
        }
      }
    }, waiting.pollAfterMs);
    return () => {
      ignore = true;
      clearTimeout(timer);
    };
  }, [waiting]);

  return { waiting, enter, leave };
}
