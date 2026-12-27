"use client";

import Form from "next/form";
import Link from "next/link";
import { useRouter } from "next/navigation";
import { api } from "@/lib/client-api";
import { clearRecent } from "@/lib/recent";
import { CATEGORIES } from "@/lib/types";
import { useSession } from "./session";

export function Header() {
  const { member, cartCount, wishedIds, unreadAlerts, refresh } = useSession();
  const router = useRouter();

  async function logout() {
    try {
      await api("/api/auth/logout", "POST");
      // 함께 쓰는 컴퓨터에서 다음 사람에게 보이지 않게 합니다.
      clearRecent();
    } finally {
      // 회원 화면을 먼저 떠나야 그 화면이 로그인 화면으로 보내지 않습니다.
      router.push("/");
      await refresh();
    }
  }

  return (
    <header className="border-b border-ink bg-paper">
      <div className="mx-auto flex max-w-6xl flex-wrap items-center gap-x-4 gap-y-2 px-4 py-3 md:gap-x-8">
        <Link href="/" className="-order-2 font-display text-3xl font-bold md:order-none" aria-label="결 홈">
          결
        </Link>
        <nav aria-label="상품 분류" className="order-last flex w-full gap-5 overflow-x-auto md:order-none md:w-auto">
          <Link href="/products" className="shrink-0 py-2 hover:text-cobalt">
            전체
          </Link>
          <Link href="/rankings" className="shrink-0 py-2 hover:text-cobalt">
            랭킹
          </Link>
          <Link href="/sale" className="shrink-0 py-2 hover:text-cobalt">
            세일
          </Link>
          <Link href="/brands" className="shrink-0 py-2 hover:text-cobalt">
            브랜드
          </Link>
          <Link href="/snaps" className="shrink-0 py-2 hover:text-cobalt">
            스냅
          </Link>
          <Link href="/coupons" className="shrink-0 py-2 hover:text-cobalt">
            쿠폰
          </Link>
          {CATEGORIES.map((c) => (
            <Link key={c.value} href={`/products?category=${c.value}`} className="shrink-0 py-2 hover:text-cobalt">
              {c.label}
            </Link>
          ))}
        </nav>
        {/* 좁은 화면에서는 장바구니를 검색 옆에 두고, 나머지는 한 줄로 두어 옆으로 밀어 봅니다. */}
        <div className="contents text-sm md:ml-auto md:flex md:flex-wrap md:items-center md:gap-x-4">
          <div className="order-2 flex w-full gap-x-4 overflow-x-auto *:shrink-0 md:contents">
            {member ? (
              <>
                {member.role === "ADMIN" && (
                  <Link href="/admin/products" className="py-2 font-semibold text-cobalt">
                    관리
                  </Link>
                )}
                {member.brand && (
                  <Link href="/partner/orders" className="py-2 font-semibold text-cobalt">
                    브랜드 관리
                  </Link>
                )}
                <Link href="/orders" className="py-2 hover:text-cobalt">
                  주문 내역
                </Link>
                <Link href="/points" className="py-2 hover:text-cobalt">
                  적립금
                </Link>
                <Link href="/alerts" className="py-2 hover:text-cobalt">
                  알림
                  {unreadAlerts > 0 && <span className="font-semibold text-cobalt"> {unreadAlerts}</span>}
                </Link>
                <button type="button" onClick={logout} className="cursor-pointer py-2 hover:text-cobalt">
                  로그아웃
                </button>
              </>
            ) : (
              <Link href="/login" className={`py-2 hover:text-cobalt ${member === undefined ? "invisible" : ""}`}>
                로그인
              </Link>
            )}
            <Link href="/recent" className="py-2 hover:text-cobalt">
              최근 본 상품
            </Link>
            <Link href="/wishes" className="py-2 hover:text-cobalt">
              찜{wishedIds.size > 0 && ` ${wishedIds.size}`}
            </Link>
          </div>
          <Link href="/cart" className="py-2 font-semibold hover:text-cobalt">
            장바구니{cartCount > 0 && ` ${cartCount}`}
          </Link>
        </div>
        <Form
          action="/products"
          role="search"
          className="-order-1 flex min-w-0 flex-1 border-b border-line md:order-none md:w-52 md:flex-initial"
        >
          <input
            name="q"
            type="search"
            aria-label="상품 검색"
            placeholder="상품, 브랜드 검색"
            className="h-10 min-w-0 flex-1 bg-transparent"
          />
          <button className="cursor-pointer px-2 text-sm font-semibold hover:text-cobalt">검색</button>
        </Form>
      </div>
    </header>
  );
}
