import Link from "next/link";
import { won, type Product } from "@/lib/types";
import { GarmentTile } from "./garment";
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

export function ProductGrid({ products }: { products: Product[] }) {
  return (
    <ul className="grid grid-cols-2 gap-x-4 gap-y-10 md:grid-cols-3 lg:grid-cols-4">
      {products.map((product) => (
        <li key={product.id} className="relative">
          <Link href={`/products/${product.id}`} className="group block">
            <GarmentTile
              category={product.category}
              color={product.colorHex}
              seed={product.id}
              className="aspect-[5/6]"
            />
            <p className="mt-3 text-sm text-muted">{product.brand}</p>
            <p className="mb-1 underline-offset-4 group-hover:underline">{product.name}</p>
            <Price product={product} />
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
