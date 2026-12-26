export default function Loading() {
  return (
    <div role="status" className="mx-auto grid max-w-6xl gap-10 px-4 pt-8 md:grid-cols-[1.2fr_1fr] md:gap-16 md:pt-12">
      <span className="sr-only">상품을 불러오는 중입니다</span>
      <div className="aspect-square bg-line/50 motion-safe:animate-pulse md:aspect-[5/6]" />
    </div>
  );
}
