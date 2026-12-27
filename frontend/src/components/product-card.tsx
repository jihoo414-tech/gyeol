import Link from "next/link";
import { koreanDateTime, won } from "@/lib/format";
import type { Product } from "@/lib/types";
import { GarmentTile } from "./garment";
import { TimeSaleLabel } from "./time-sale";
import { WishButton } from "./wish-button";

export function Price({ product, large = false }: { product: Product; large?: boolean }) {
  return (
    <p className={`flex flex-wrap items-baseline gap-x-2 ${large ? "text-2xl" : ""}`}>
      {product.discountRate > 0 && <span className="font-semibold text-cobalt">{product.discountRate}%</span>}
      <span className="font-semibold">{won(product.salePrice)}</span>
      {product.discountRate > 0 && (
        <del className="text-sm text-muted">
          <span className="sr-only">정가 </span>
          {won(product.listPrice)}
        </del>
      )}
    </p>
  );
}

/** 리뷰가 없으면 아무것도 보여 주지 않습니다. */
function Rating({ product }: { product: Product }) {
  if (product.averageRating === null) return null;
  return (
    <p className="mt-1 text-sm text-muted tabular-nums">
      <span aria-hidden="true" className="text-cobalt">
        ★{" "}
      </span>
      <span className="sr-only">별점 </span>
      {product.averageRating.toFixed(1)} · 리뷰 {product.reviewCount.toLocaleString("ko-KR")}
    </p>
  );
}

/** sold를 넘기면 순위와 기간 판매량을 함께 보여 줍니다. */
export function ProductGrid({ products, sold }: { products: Product[]; sold?: number[] }) {
  return (
    <ul className="grid grid-cols-2 gap-x-4 gap-y-10 md:grid-cols-3 lg:grid-cols-4">
      {products.map((product, index) => (
        <li key={product.id} className="relative">
          <Link href={`/products/${product.id}`} className="group block">
            <GarmentTile
              product={product}
              sizes="(min-width: 1152px) 270px, (min-width: 1024px) 25vw, (min-width: 768px) 33vw, 50vw"
              className="aspect-[5/6]"
            />
            {sold && (
              <span className="absolute top-0 left-0 grid size-10 place-items-center bg-ink font-semibold text-white tabular-nums">
                <span>
                  {index + 1}
                  <span className="sr-only">위</span>
                </span>
              </span>
            )}
            <p className="mt-3 text-sm text-muted">{product.brand}</p>
            <p className="mb-1 underline-offset-4 group-hover:underline">{product.name}</p>
            <Price product={product} />
            {product.timeSale && <TimeSaleLabel endsAt={product.timeSale.endsAt} className="mt-1" />}
            <Rating product={product} />
            {product.release && (
              <p className="mt-1 text-sm font-semibold text-cobalt">
                {product.release.opened ? "한정 발매" : `${koreanDateTime(product.release.opensAt)} 발매`}
              </p>
            )}
            {sold && sold[index] > 0 && <p className="mt-1 text-sm text-muted">{sold[index]}개 판매</p>}
          </Link>
          <WishButton product={product} className="absolute top-1 right-1" />
        </li>
      ))}
    </ul>
  );
}

export function GridPlaceholder({ count = 8 }: { count?: number }) {
  return (
    <div role="status" className="grid grid-cols-2 gap-x-4 gap-y-10 md:grid-cols-3 lg:grid-cols-4">
      <span className="sr-only">상품을 불러오는 중입니다</span>
      {Array.from({ length: count }, (_, i) => (
        <div key={i} className="mb-20 aspect-[5/6] bg-line/50 motion-safe:animate-pulse" />
      ))}
    </div>
  );
}
