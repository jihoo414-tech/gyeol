"use client";

import Link from "next/link";
import { useEffect, type ReactNode } from "react";
import { GarmentTile } from "@/components/garment";
import { useSession } from "@/components/session";
import { api } from "@/lib/client-api";
import type { Product } from "@/lib/types";

type Alert = { optionId: number; product: Product; size: string; read: boolean };

/** 도착한 알림을 읽었다고 서버에만 알립니다. 화면에는 이번에 새로 온 표시를 남겨 둡니다. */
export function useMarkRead<T extends Alert>(path: string, alerts: T[] | undefined, arrived: (alert: T) => boolean) {
  const { refreshAlerts } = useSession();
  useEffect(() => {
    const unread = alerts?.filter((alert) => arrived(alert) && !alert.read).map((alert) => alert.optionId) ?? [];
    if (unread.length === 0) return;
    api(`${path}/read`, "POST", { optionIds: unread })
      .then(refreshAlerts)
      // 실패하면 읽지 않은 알림으로 남고, 다음에 열 때 다시 시도합니다.
      .catch(() => {});
  }, [path, alerts, arrived, refreshAlerts]);
}

export function AlertRow({
  alert,
  arrived,
  children,
  actions,
}: {
  alert: Alert;
  arrived: boolean;
  children: ReactNode;
  actions: ReactNode;
}) {
  const { product, size, read } = alert;
  return (
    <li className="flex items-center gap-4 border-b border-line py-5">
      <Link href={`/products/${product.id}`} className="group flex min-w-0 flex-1 items-center gap-4">
        <GarmentTile product={product} sizes="80px" className="aspect-[5/6] w-20 shrink-0" />
        <span className="min-w-0">
          {arrived && !read && (
            <span className="mb-1 inline-block bg-citron px-1.5 text-sm font-semibold">새 알림</span>
          )}
          <span className="block text-sm text-muted">{product.brand}</span>
          <span className="block underline-offset-4 group-hover:underline">
            {product.name} / {size}
          </span>
          {children}
        </span>
      </Link>
      <span className="flex shrink-0 flex-col items-end text-sm">{actions}</span>
    </li>
  );
}
