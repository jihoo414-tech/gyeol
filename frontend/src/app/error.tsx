"use client";

export default function ErrorPage() {
  return (
    <div className="mx-auto max-w-6xl px-4 py-24">
      <h1 className="font-display text-3xl font-bold">화면을 불러오지 못했습니다</h1>
      <p className="mt-3 text-muted">상품 서버가 켜져 있는지 확인한 뒤 다시 시도해 주세요.</p>
      <button type="button" className="btn mt-8" onClick={() => window.location.reload()}>
        다시 시도
      </button>
    </div>
  );
}
