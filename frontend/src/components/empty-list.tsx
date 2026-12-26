import Link from "next/link";

/** 아직 담거나 본 상품이 없을 때 상품 목록으로 안내합니다. */
export function EmptyList({ text, hint, className = "py-8" }: { text: string; hint?: string; className?: string }) {
  return (
    <div className={className}>
      <p className="text-lg">{text}</p>
      {hint && <p className="mt-2 text-muted">{hint}</p>}
      <Link href="/products" className="btn mt-6">
        상품 보러 가기
      </Link>
    </div>
  );
}
