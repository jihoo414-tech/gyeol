"use client";

import {
  createContext,
  Fragment,
  useCallback,
  useContext,
  useEffect,
  useMemo,
  useRef,
  useState,
  type ReactNode,
} from "react";
import { api } from "@/lib/client-api";
import type { Member } from "@/lib/types";

type Session = {
  /** undefined는 아직 확인 중, null은 비로그인 */
  member: Member | null | undefined;
  /** 로그인한 회원이 로그아웃하거나 다른 회원으로 바뀔 때마다 늘어납니다. */
  memberChanges: number;
  cartCount: number;
  wishedIds: ReadonlySet<number>;
  /** 아직 읽지 않은 재입고와 희망 가격 알림 수 */
  unreadAlerts: number;
  setWished: (productId: number, wished: boolean) => Promise<void>;
  refresh: () => Promise<void>;
  refreshAlerts: () => Promise<void>;
};

const NONE: ReadonlySet<number> = new Set();

const SessionContext = createContext<Session | null>(null);

export function SessionProvider({ children }: { children: ReactNode }) {
  const [member, setMember] = useState<Member | null>();
  const [memberChanges, setMemberChanges] = useState(0);
  const lastMemberId = useRef<number | undefined>(undefined);
  const lastRequest = useRef(0);
  const [cartCount, setCartCount] = useState(0);
  const [wishedIds, setWishedIds] = useState(NONE);
  const [unreadAlerts, setUnreadAlerts] = useState(0);

  const refresh = useCallback(async () => {
    // 로그아웃한 뒤에 앞선 응답이 늦게 와도 되돌아가지 않게 마지막 요청의 결과만 씁니다.
    const request = ++lastRequest.current;
    try {
      const current = (await api<Member | undefined>("/api/auth/me")) ?? null;
      const [cart, wishes] = current
        ? await Promise.allSettled([api<{ count: number }>("/api/cart/count"), api<number[]>("/api/wishes/ids")])
        : [];
      if (request !== lastRequest.current) return;
      const changed = lastMemberId.current !== current?.id;
      if (changed && lastMemberId.current !== undefined) setMemberChanges((count) => count + 1);
      lastMemberId.current = current?.id;
      setMember(current);
      // 장바구니나 찜을 못 받아도 로그인은 그대로입니다. 같은 회원이면 이전 숫자를 남겨 둡니다.
      if (cart?.status === "fulfilled") setCartCount(cart.value.count);
      else if (changed) setCartCount(0);
      if (wishes?.status === "fulfilled") setWishedIds(new Set(wishes.value));
      else if (changed) setWishedIds(NONE);
      if (!current) setUnreadAlerts(0);
    } catch {
      if (request !== lastRequest.current) return;
      setMember(null);
      setCartCount(0);
      setWishedIds(NONE);
      setUnreadAlerts(0);
    }
  }, []);

  const refreshAlerts = useCallback(async () => {
    try {
      const counts = await Promise.all(
        ["restock", "price"].map((kind) => api<{ count: number }>(`/api/${kind}-alerts/unread-count`)),
      );
      setUnreadAlerts(counts.reduce((sum, { count }) => sum + count, 0));
    } catch {
      // 숫자를 못 받아도 쇼핑에는 문제가 없으므로 이전 값을 그대로 둡니다.
    }
  }, []);

  const setWished = useCallback(async (productId: number, wished: boolean) => {
    await api(`/api/wishes/${productId}`, wished ? "PUT" : "DELETE");
    setWishedIds((current) => {
      const next = new Set(current);
      if (wished) next.add(productId);
      else next.delete(productId);
      return next;
    });
  }, []);

  useEffect(() => {
    // eslint-disable-next-line react-hooks/set-state-in-effect -- 응답을 받은 뒤에만 상태를 바꿉니다.
    void refresh();
  }, [refresh]);

  const value = useMemo(
    () => ({ member, memberChanges, cartCount, wishedIds, unreadAlerts, setWished, refresh, refreshAlerts }),
    [member, memberChanges, cartCount, wishedIds, unreadAlerts, setWished, refresh, refreshAlerts],
  );
  return <SessionContext value={value}>{children}</SessionContext>;
}

/**
 * Next.js는 지나온 화면을 숨긴 채 남겨 두었다가 다시 열 때 보여 줍니다.
 * 회원이 바뀌면 화면을 모두 새로 만들어, 앞사람의 주문이나 배송지가 다음 사람에게 보이지 않게 합니다.
 */
export function MemberScope({ children }: { children: ReactNode }) {
  return <Fragment key={useSession().memberChanges}>{children}</Fragment>;
}

export function useSession() {
  const session = useContext(SessionContext);
  if (!session) throw new Error("SessionProvider가 필요합니다.");
  return session;
}
