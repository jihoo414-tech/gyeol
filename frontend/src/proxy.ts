import { NextResponse, type NextRequest } from "next/server";

const backendUrl = process.env.BACKEND_URL ?? "http://localhost:8080";

export const config = { matcher: "/_next/image" };

/**
 * 지운 사진은 줄인 사진도 열리지 않게 합니다.
 * Next.js는 원본이 없어져도 줄여 둔 사진을 계속 내보내므로, 보관 시간을 줄이는 것만으로는 막을 수 없습니다.
 */
export async function proxy(request: NextRequest) {
  const url = request.nextUrl.searchParams.get("url");
  if (!url?.startsWith("/api/images/")) return NextResponse.next();
  try {
    const { status } = await fetch(new URL(url, backendUrl), { method: "HEAD", cache: "no-store" });
    if (status === 404) return new NextResponse(null, { status: 404 });
  } catch {
    // 백엔드가 잠시 꺼져 있으면 보관한 사진이라도 보여 줍니다.
  }
  return NextResponse.next();
}
