import Link from "next/link";
import type { ProductQuestion } from "@/lib/types";

/** 어느 상품의 문의인지 보여 줍니다. 판매를 멈춘 상품은 상세 화면이 없어 링크를 걸지 않습니다. */
export function QuestionProduct({ item }: { item: ProductQuestion }) {
  const name = `${item.brand} ${item.productName}`;
  return (
    <p className="mb-1 font-semibold wrap-anywhere">
      {item.onSale ? (
        <Link href={`/products/${item.productId}#questions`} className="underline underline-offset-4 hover:text-cobalt">
          {name}
        </Link>
      ) : (
        <>
          {name} <span className="text-sm font-normal text-muted">(판매 중지)</span>
        </>
      )}
    </p>
  );
}
