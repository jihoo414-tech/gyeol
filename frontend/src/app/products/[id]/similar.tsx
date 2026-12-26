import { ProductGrid } from "@/components/product-card";
import { getSimilar } from "@/lib/server-api";
import type { Product } from "@/lib/types";

export async function Similar({ productId }: { productId: number }) {
  let products: Product[];
  try {
    products = await getSimilar(productId);
  } catch {
    // 추천을 불러오지 못해도 상품은 볼 수 있어야 합니다.
    return null;
  }
  if (products.length === 0) return null;
  return (
    <section aria-labelledby="similar-title" className="border-t border-ink pt-8 md:col-span-2">
      <h2 id="similar-title" className="mb-6 font-display text-2xl font-bold">
        비슷한 상품
      </h2>
      <ProductGrid products={products} />
    </section>
  );
}
