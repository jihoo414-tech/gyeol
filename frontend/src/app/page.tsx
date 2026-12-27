import Link from "next/link";
import { Suspense } from "react";
import { Garment } from "@/components/garment";
import { GridPlaceholder, ProductGrid } from "@/components/product-card";
import { RecentShelf } from "@/components/recent-products";
import { RecommendedShelf } from "@/components/recommended-products";
import { getProducts } from "@/lib/server-api";

async function Shelf({ sort, size }: { sort: string; size: string }) {
  return <ProductGrid products={(await getProducts({ sort, size })).items} />;
}

/** 홈에서 "곧 끝나는" 세일로 보는 남은 시간 */
const ENDING_SOON_MS = 3 * 24 * 60 * 60 * 1000;

async function getEndingSale() {
  const { items } = await getProducts({ timeSale: "true", sort: "ENDING_SOON", size: "4" });
  const deadline = Date.now() + ENDING_SOON_MS;
  return items.filter((product) => product.timeSale && Date.parse(product.timeSale.endsAt) <= deadline);
}

/** 곧 끝나는 타임세일이 없으면 자리를 차지하지 않습니다. */
async function EndingSaleShelf() {
  const products = await getEndingSale();
  if (products.length === 0) return null;
  return (
    <section aria-labelledby="ending-sale-title" className="pt-16">
      <div className="mb-6 flex items-baseline justify-between">
        <h2 id="ending-sale-title" className="font-display text-2xl font-bold">
          곧 끝나는 세일
        </h2>
        <Link href="/sale" className="text-sm underline underline-offset-4 hover:text-cobalt">
          세일 모두 보기
        </Link>
      </div>
      <ProductGrid products={products} />
    </section>
  );
}

export default function Home() {
  return (
    <>
      <section className="overflow-hidden bg-citron">
        <div className="mx-auto grid max-w-6xl items-end gap-8 px-4 pt-14 md:grid-cols-2 md:pt-20">
          <div className="pb-4 md:pb-20">
            <h1 className="font-display text-5xl leading-tight font-bold md:text-6xl">
              만졌을 때
              <br />
              좋은 옷부터
            </h1>
            <p className="mt-5 max-w-sm text-lg">
              능직, 골지, 헤링본. 같은 색도 결이 다르면 다른 옷이 됩니다.
            </p>
            <Link href="/products?category=OUTER" className="btn mt-8">
              겨울 아우터 보기
            </Link>
          </div>
          <div className="flex justify-center -space-x-16 md:-space-x-20">
            <Garment category="PANTS" color="#33415C" seed={1} className="mt-16 w-1/2 max-w-64 -rotate-6" />
            <Garment category="OUTER" color="#B5573A" seed={3} className="z-10 w-3/5 max-w-80" />
            <Garment category="TOP" color="#F3F5F6" seed={2} className="mt-20 w-1/2 max-w-64 rotate-6" />
          </div>
        </div>
      </section>
      <div className="mx-auto max-w-6xl px-4">
        <Suspense fallback={null}>
          <EndingSaleShelf />
        </Suspense>
        <RecommendedShelf />
        <section className="pt-16">
          <div className="mb-6 flex items-baseline justify-between">
            <h2 className="font-display text-2xl font-bold">많이 팔린 옷</h2>
            <Link href="/products" className="text-sm underline underline-offset-4 hover:text-cobalt">
              전체 보기
            </Link>
          </div>
          <Suspense fallback={<GridPlaceholder />}>
            <Shelf sort="POPULAR" size="8" />
          </Suspense>
        </section>
        <section className="pt-20">
          <div className="mb-6 flex items-baseline justify-between">
            <h2 className="font-display text-2xl font-bold">새로 들어온 옷</h2>
            <Link href="/products?sort=NEWEST" className="text-sm underline underline-offset-4 hover:text-cobalt">
              신상품 더 보기
            </Link>
          </div>
          <Suspense fallback={<GridPlaceholder count={4} />}>
            <Shelf sort="NEWEST" size="4" />
          </Suspense>
        </section>
        <RecentShelf />
      </div>
    </>
  );
}
