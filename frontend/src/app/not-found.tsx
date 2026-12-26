import Link from "next/link";

export default function NotFound() {
  return (
    <div className="mx-auto max-w-6xl px-4 py-24">
      <h1 className="font-display text-3xl font-bold">찾는 페이지가 없습니다</h1>
      <p className="mt-3 text-muted">주소가 바뀌었거나 판매가 끝난 상품일 수 있습니다.</p>
      <Link href="/products" className="btn mt-8">
        전체 상품 보기
      </Link>
    </div>
  );
}
