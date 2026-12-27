import { notFound } from "next/navigation";
import { ProductEditor } from "@/app/admin/products/[id]/product-editor";

export default async function PartnerProductPage({ params }: PageProps<"/partner/products/[id]">) {
  const { id } = await params;
  if (!/^\d{1,18}$/.test(id)) notFound();
  return <ProductEditor id={id} />;
}
