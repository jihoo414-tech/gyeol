"use client";

import { createContext, useCallback, useContext, useEffect, useMemo, useState, type ReactNode } from "react";
import { api } from "@/lib/client-api";
import type { CartLine, Member } from "@/lib/types";

type Session = {
  /** undefined는 아직 확인 중, null은 비로그인 */
  member: Member | null | undefined;
  cartCount: number;
  refresh: () => Promise<void>;
};

const SessionContext = createContext<Session | null>(null);

export function SessionProvider({ children }: { children: ReactNode }) {
  const [member, setMember] = useState<Member | null>();
  const [cartCount, setCartCount] = useState(0);

  const refresh = useCallback(async () => {
    try {
      const current = (await api<Member | undefined>("/api/auth/me")) ?? null;
      const cart = current ? await api<CartLine[]>("/api/cart") : [];
      setMember(current);
      setCartCount(cart.length);
    } catch {
      setMember(null);
      setCartCount(0);
    }
  }, []);

  useEffect(() => {
    // eslint-disable-next-line react-hooks/set-state-in-effect -- 응답을 받은 뒤에만 상태를 바꿉니다.
    void refresh();
  }, [refresh]);

  const value = useMemo(() => ({ member, cartCount, refresh }), [member, cartCount, refresh]);
  return <SessionContext value={value}>{children}</SessionContext>;
}

export function useSession() {
  const session = useContext(SessionContext);
  if (!session) throw new Error("SessionProvider가 필요합니다.");
  return session;
}
