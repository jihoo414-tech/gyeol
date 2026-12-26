import type { Metadata } from "next";
import { Hahmlet, IBM_Plex_Sans_KR } from "next/font/google";
import { Suspense } from "react";
import { AlertWatcher } from "@/components/alert-watcher";
import { Header } from "@/components/header";
import { MemberScope, SessionProvider } from "@/components/session";
import "./globals.css";

const title = Hahmlet({ variable: "--font-title", weight: ["500", "700"], preload: false });
const body = IBM_Plex_Sans_KR({ variable: "--font-body", weight: ["400", "600"], preload: false });

export const metadata: Metadata = {
  title: { default: "결 | 촉감으로 고르는 옷", template: "%s | 결" },
  description: "가상의 브랜드로 만든 학습용 패션 쇼핑몰입니다.",
};

export default function RootLayout({ children }: LayoutProps<"/">) {
  return (
    <html lang="ko" className={`${title.variable} ${body.variable}`}>
      <body className="flex min-h-dvh flex-col font-sans antialiased">
        <SessionProvider>
          <Header />
          <Suspense>
            <AlertWatcher />
          </Suspense>
          <main className="flex-1">
            <MemberScope>{children}</MemberScope>
          </main>
        </SessionProvider>
        <footer className="mt-20 border-t border-line">
          <p className="mx-auto max-w-6xl px-4 py-8 text-sm text-muted">
            학습용 프로젝트입니다. 브랜드와 상품은 모두 가상이며 실제로 결제되거나 배송되지 않습니다.
          </p>
        </footer>
      </body>
    </html>
  );
}
