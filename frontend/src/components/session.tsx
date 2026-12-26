"use client";

import { createContext, useCallback, useContext, useEffect, useMemo, useState, type ReactNode } from "react";
import { api } from "@/lib/client-api";
import type { CartLine, Member, Product } from "@/lib/types";

type Session = {
  /** undefined는 아직 확인 중, null은 비로그인 */
  member: Member | null | undefined;
  cartCount: number;
  wishedIds: ReadonlySet<number>;
  setWished: (productId: number, wished: boolean) => Promise<void>;
  refresh: () => Promise<void>;
};

const NONE: ReadonlySet<number> = new Set();

const SessionContext = createContext<Session | null>(null);

export function SessionProvider({ children }: { children: ReactNode }) {
  const [member, setMember] = useState<Member | null>();
  const [cartCount, setCartCount] = useState(0);
  const [wishedIds, setWishedIds] = useState(NONE);

  const refresh = useCallback(async () => {
    try {
      const current = (await api<Member | undefined>("/api/auth/me")) ?? null;
      const [cart, wishes] = current
        ? await Promise.all([api<CartLine[]>("/api/cart"), api<Product[]>("/api/wishes")])
        : [[], []];
      setMember(current);
      setCartCount(cart.length);
      setWishedIds(new Set(wishes.map((product) => product.id)));
    } catch {
      setMember(null);
      setCartCount(0);
      setWishedIds(NONE);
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
    () => ({ member, cartCount, wishedIds, setWished, refresh }),
    [member, cartCount, wishedIds, setWished, refresh],
  );
  return <SessionContext value={value}>{children}</SessionContext>;
}

export function useSession() {
  const session = useContext(SessionContext);
  if (!session) throw new Error("SessionProvider가 필요합니다.");
  return session;
}
