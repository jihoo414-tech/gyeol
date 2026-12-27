import type { Metadata } from "next";
import Link from "next/link";
import { notFound } from "next/navigation";
import { Suspense } from "react";
import { GarmentTile } from "@/components/garment";
import { Price } from "@/components/product-card";
import { RecordView } from "@/components/recent-products";
import { ProductTimeSale } from "@/components/time-sale";
import { WishButton } from "@/components/wish-button";
import { getProduct } from "@/lib/server-api";
import { CATEGORIES, SUB_CATEGORIES } from "@/lib/types";
import { BuyBox } from "./buy-box";
import { Gallery } from "./gallery";
import { Questions } from "./questions";
import { Reviews } from "./reviews";
import { Similar } from "./similar";
import { ProductSnaps } from "./snaps";

export async function generateMetadata({ params }: PageProps<"/products/[id]">): Promise<Metadata> {
  const detail = await getProduct((await params).id);
  return { title: detail?.product.name ?? "상품" };
}

export default async function ProductPage({ params }: PageProps<"/products/[id]">) {
  const { id } = await params;
  const detail = await getProduct(id);
  if (!detail) notFound();
  const { product, description, options, imageIds } = detail;
  const category = CATEGORIES.find((c) => c.value === product.category);
  const subCategory = SUB_CATEGORIES.find((s) => s.value === product.subCategory);

  return (
    <article className="mx-auto grid max-w-6xl gap-10 px-4 pt-8 md:grid-cols-[1.2fr_1fr] md:gap-16 md:pt-12">
      {imageIds.length > 0 ? (
        <Gallery name={product.name} imageIds={imageIds} />
      ) : (
        <GarmentTile product={product} sizes="100vw" className="aspect-square md:aspect-[5/6]" />
      )}
      <div className="md:pt-6">
        <nav aria-label="상품 위치" className="flex gap-2 text-sm text-muted">
          <Link
            href={`/products?category=${product.category}`}
            className="underline underline-offset-4 hover:text-cobalt"
          >
            {category?.label}
          </Link>
          <span aria-hidden>›</span>
          <Link
            href={`/products?category=${product.category}&subCategory=${product.subCategory}`}
            className="underline underline-offset-4 hover:text-cobalt"
          >
            {subCategory?.label}
          </Link>
        </nav>
        <p className="mt-6">
          <Link href={`/brands/${product.brandId}`} className="underline-offset-4 hover:text-cobalt hover:underline">
            {product.brand}
          </Link>
        </p>
        <h1 className="mt-1 mb-4 font-display text-3xl font-bold md:text-4xl">{product.name}</h1>
        <div className="flex items-center justify-between gap-4">
          <Price product={product} large />
          <WishButton product={product} />
        </div>
        {product.timeSale && <ProductTimeSale endsAt={product.timeSale.endsAt} />}
        <p className="mt-6 max-w-prose leading-relaxed">{description}</p>
        <BuyBox productId={product.id} productPrice={product.salePrice} options={options} release={product.release} />
      </div>
      <ProductSnaps productId={product.id} />
      <Reviews productId={product.id} />
      <Questions productId={product.id} />
      <Suspense>
        <Similar productId={product.id} />
      </Suspense>
      <RecordView productId={product.id} />
    </article>
  );
}
