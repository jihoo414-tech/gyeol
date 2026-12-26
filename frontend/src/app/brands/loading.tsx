export default function Loading() {
  return (
    <div role="status" className="mx-auto max-w-6xl px-4 pt-32">
      <span className="sr-only">브랜드를 불러오는 중입니다</span>
      {Array.from({ length: 4 }, (_, i) => (
        <div key={i} className="mb-3 h-16 bg-line/50 motion-safe:animate-pulse" />
      ))}
    </div>
  );
}
