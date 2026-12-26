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
    // 저장한 사진은 바뀌지 않으므로 줄인 결과를 오래 보관합니다.
    localPatterns: [{ pathname: "/api/images/*", search: "" }],
    minimumCacheTTL: 60 * 60 * 24 * 30,
  },
  // 브라우저에서는 같은 주소로 요청하므로 세션 쿠키와 CSRF 쿠키를 그대로 쓸 수 있습니다.
  async rewrites() {
    return [{ source: "/api/:path*", destination: `${backendUrl}/api/:path*` }];
  },
};

export default nextConfig;
