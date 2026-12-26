import Link from "next/link";
import { notFound } from "next/navigation";
import { Suspense } from "react";
import { GarmentTile } from "@/components/garment";
import { Price } from "@/components/product-card";
import { RecordView } from "@/components/recent-products";
import { WishButton } from "@/components/wish-button";
import { getProduct } from "@/lib/server-api";
import { CATEGORIES } from "@/lib/types";
import { BuyBox } from "./buy-box";
import { Gallery } from "./gallery";
import { Reviews } from "./reviews";
import { Similar } from "./similar";

export default async function ProductPage({ params }: PageProps<"/products/[id]">) {
  const { id } = await params;
  const detail = /^\d{1,18}$/.test(id) ? await getProduct(id) : null;
  if (!detail) notFound();
  const { product, description, options, imageIds } = detail;
  const category = CATEGORIES.find((c) => c.value === product.category);

  return (
    <article className="mx-auto grid max-w-6xl gap-10 px-4 pt-8 md:grid-cols-[1.2fr_1fr] md:gap-16 md:pt-12">
      {imageIds.length > 0 ? (
        <Gallery name={product.name} imageIds={imageIds} />
      ) : (
        <GarmentTile
          category={product.category}
          color={product.colorHex}
          seed={product.id}
          sizes="100vw"
          className="aspect-square md:aspect-[5/6]"
        />
      )}
      <div className="md:pt-6">
        <Link
          href={`/products?category=${product.category}`}
          className="text-sm text-muted underline underline-offset-4 hover:text-cobalt"
        >
          {category?.label}
        </Link>
        <p className="mt-6">{product.brand}</p>
        <h1 className="mt-1 mb-4 font-display text-3xl font-bold md:text-4xl">{product.name}</h1>
        <div className="flex items-center justify-between gap-4">
          <Price product={product} large />
          <WishButton product={product} />
        </div>
        <p className="mt-6 max-w-prose leading-relaxed">{description}</p>
        <BuyBox productId={product.id} options={options} />
      </div>
      <Reviews productId={product.id} />
      <Suspense>
        <Similar productId={product.id} />
      </Suspense>
      <RecordView productId={product.id} />
    </article>
  );
}
