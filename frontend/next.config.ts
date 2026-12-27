import type { NextConfig } from "next";

const backendUrl = process.env.BACKEND_URL ?? "http://localhost:8080";

const nextConfig: NextConfig = {
  cacheComponents: true,
  partialPrefetching: true,
  turbopack: {
    rules: {
      "*.css": {
        loaders: ["@tailwindcss/turbopack"],
        as: "*.css",
      },
    },
  },
  images: {
    localPatterns: [{ pathname: "/api/images/*", search: "" }],
    // 브라우저가 보관하는 시간. ImageController의 max-age와 함께 바꿉니다. (둘 중 긴 값을 씁니다)
    minimumCacheTTL: 60 * 60,
  },
  // 이미 보낸 링크나 저장해 둔 주소로 들어와도 열리게 합니다.
  async redirects() {
    return [{ source: "/restock-alerts", destination: "/alerts", permanent: true }];
  },
  // 브라우저에서는 같은 주소로 요청하므로 세션 쿠키와 CSRF 쿠키를 그대로 쓸 수 있습니다.
  async rewrites() {
    return [{ source: "/api/:path*", destination: `${backendUrl}/api/:path*` }];
  },
};

export default nextConfig;
