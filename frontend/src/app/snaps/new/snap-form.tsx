"use client";

import Link from "next/link";
import { useRouter } from "next/navigation";
import { useEffect, useState, type FormEvent } from "react";
import { ErrorText } from "@/components/error-text";
import { LoadState } from "@/components/member-data";
import { useSession } from "@/components/session";
import { useAction } from "@/components/use-action";
import { api, ApiError } from "@/lib/client-api";
import { photoForm } from "@/lib/photo";
import type { Product } from "@/lib/types";
import { ProductPicker } from "./product-picker";

export function SnapForm({ initialProduct }: { initialProduct?: Product }) {
  const router = useRouter();
  const { member } = useSession();
  const initial = initialProduct ? [initialProduct] : [];
  const [products, setProducts] = useState<Product[]>(initial);
  /** 올린 횟수. 바뀌면 상품 찾기를 새로 만들어 검색어와 찾은 상품을 비웁니다. */
  const [uploads, setUploads] = useState(0);
  const [preview, setPreview] = useState<string | null>(null);
  const { busy, error, run } = useAction();

  useEffect(() => {
    if (preview) return () => URL.revokeObjectURL(preview);
  }, [preview]);

  if (member === undefined) return <LoadState error="" />;
  if (member === null) {
    const next = `/snaps/new${initialProduct ? `?productId=${initialProduct.id}` : ""}`;
    return (
      <div className="py-8">
        <p className="text-lg">로그인하면 구매하지 않아도 스냅을 올릴 수 있습니다.</p>
        <Link href={`/login?next=${encodeURIComponent(next)}`} className="btn mt-6">
          로그인
        </Link>
      </div>
    );
  }

  function submit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    const form = event.currentTarget;
    const values = new FormData(form);
    void run(async () => {
      if (products.length === 0) throw new ApiError(0, "사진 속 상품을 하나 이상 골라 주세요.");
      const body = await photoForm(values.get("photo") as File);
      body.append("content", String(values.get("content")));
      products.forEach((product) => body.append("productIds", String(product.id)));
      const { id } = await api<{ id: number }>("/api/snaps", "POST", body);
      // 이 화면은 숨은 채 남으므로 다음에 열 때 비어 있게 합니다.
      form.reset();
      setProducts(initial);
      setUploads((count) => count + 1);
      setPreview(null);
      router.push(`/snaps/${id}`);
    });
  }

  return (
    <form onSubmit={submit} className="mt-8 space-y-8">
      <div>
        <label className="block font-semibold">
          코디 사진
          <input
            type="file"
            name="photo"
            required
            accept="image/jpeg,image/png,image/webp"
            onChange={(event) => {
              const file = event.currentTarget.files?.[0];
              setPreview(file ? URL.createObjectURL(file) : null);
            }}
            className="mt-1.5 block w-full border border-line bg-white p-3 text-base font-normal"
          />
        </label>
        <p className="mt-2 text-sm text-muted">직접 찍은 사진 한 장을 올려 주세요. 다른 사람의 얼굴이 나오지 않게 해 주세요.</p>
        {preview && (
          // eslint-disable-next-line @next/next/no-img-element -- 아직 올리지 않은 파일이라 next/image로 줄일 수 없습니다.
          <img src={preview} alt="고른 사진 미리 보기" className="mt-4 max-h-96 max-w-full bg-white object-contain" />
        )}
      </div>
      <ProductPicker key={uploads} products={products} onChange={setProducts} />
      <label className="block font-semibold">
        내용 (선택)
        <textarea
          name="content"
          maxLength={500}
          rows={4}
          placeholder="키와 입은 사이즈, 코디한 이유를 적어 주면 도움이 됩니다."
          className="mt-1.5 block w-full border border-line bg-white p-3 text-base font-normal"
        />
      </label>
      <ErrorText>{error}</ErrorText>
      <button className="btn" disabled={busy}>
        {busy ? "올리는 중" : "올리기"}
      </button>
    </form>
  );
}
