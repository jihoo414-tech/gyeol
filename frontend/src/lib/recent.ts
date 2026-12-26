"use client";

import { useSyncExternalStore } from "react";

const KEY = "gyeol.recent";
/** 백엔드(RecommendController)가 한 번에 받는 개수와 같습니다. */
const MAX = 20;
const NONE: number[] = [];

const listeners = new Set<() => void>();
let raw: string | null = null;
let ids = NONE;

/** 저장된 값이 그대로면 같은 배열을 돌려줘야 화면이 다시 그려지지 않습니다. */
function read(): number[] {
  let next: string | null = null;
  try {
    next = localStorage.getItem(KEY);
  } catch {
    // 저장소를 막아 둔 브라우저에서는 기록 없이 동작합니다.
  }
  if (next !== raw) {
    raw = next;
    ids = parse(next);
  }
  return ids;
}

function parse(text: string | null) {
  try {
    const value: unknown = JSON.parse(text ?? "[]");
    if (!Array.isArray(value)) return NONE;
    return [...new Set<number>(value.filter((id) => Number.isSafeInteger(id) && id > 0))].slice(0, MAX);
  } catch {
    return NONE;
  }
}

function write(next: number[]) {
  try {
    if (next.length > 0) localStorage.setItem(KEY, JSON.stringify(next));
    else localStorage.removeItem(KEY);
  } catch {
    return;
  }
  listeners.forEach((listener) => listener());
}

function subscribe(listener: () => void) {
  listeners.add(listener);
  // 다른 탭에서 본 상품도 바로 반영합니다.
  window.addEventListener("storage", listener);
  return () => {
    listeners.delete(listener);
    window.removeEventListener("storage", listener);
  };
}

export const addRecent = (id: number) => write([id, ...read().filter((other) => other !== id)].slice(0, MAX));

export const clearRecent = () => write(NONE);

/** 최근에 본 순서의 상품 id. 브라우저에서 읽기 전에는 undefined입니다. */
export const useRecentIds = () => useSyncExternalStore<number[] | undefined>(subscribe, read, () => undefined);
