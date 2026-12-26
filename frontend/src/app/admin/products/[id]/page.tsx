import { notFound } from "next/navigation";
import { ProductEditor } from "./product-editor";

export default async function AdminProductPage({ params }: PageProps<"/admin/products/[id]">) {
  const { id } = await params;
  if (!/^\d{1,18}$/.test(id)) notFound();
  return <ProductEditor id={id} />;
}
