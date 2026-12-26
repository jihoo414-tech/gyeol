"use client";

import Image from "next/image";
import type { ChangeEvent } from "react";
import { useAction } from "@/components/use-action";
import { api } from "@/lib/client-api";
import { photoForm } from "@/lib/photo";
import { imageSrc } from "@/lib/types";
import { ResultText } from "../../result-text";

const MAX_PHOTOS = 10;

export function Photos({
  productUrl,
  imageIds,
  onChange,
}: {
  productUrl: string;
  imageIds: string[];
  onChange: () => Promise<void>;
}) {
  const { busy, result, run } = useAction();
  const full = imageIds.length >= MAX_PHOTOS;

  function add(event: ChangeEvent<HTMLInputElement>) {
    const input = event.currentTarget;
    const files = Array.from(input.files ?? []);
    // 같은 파일을 다시 골라도 change가 일어나게 비웁니다.
    input.value = "";
    if (files.length === 0) return;
    void run(async () => {
      try {
        // 고른 순서대로 보이도록 한 장씩 올립니다.
        for (const file of files) await api(`${productUrl}/images`, "POST", await photoForm(file));
      } finally {
        // 중간에 실패해도 앞에서 올린 사진은 보여 줍니다.
        await onChange();
      }
    }, `사진 ${files.length}장을 올렸습니다.`);
  }

  function change(path: string, method: string, done: string) {
    void run(async () => {
      await api(`${productUrl}/images/${path}`, method);
      await onChange();
    }, done);
  }

  return (
    <section aria-labelledby="photos-title" className="mt-10 max-w-2xl">
      <h2 id="photos-title" className="font-display text-2xl font-bold">
        사진
      </h2>
      <p className="mt-2 text-sm text-muted">
        {imageIds.length === 0
          ? "사진이 없어서 상점에는 분류에 맞는 그림이 보입니다."
          : "첫 번째 사진이 목록에 보이는 대표 사진입니다."}
      </p>
      {imageIds.length > 0 && (
        <ul className="mt-4 grid grid-cols-2 gap-4 sm:grid-cols-4">
          {imageIds.map((id, index) => (
            <li key={id}>
              <div className="relative aspect-[5/6] overflow-hidden bg-white">
                <Image
                  src={imageSrc(id)}
                  alt={`상품 사진 ${index + 1}`}
                  fill
                  sizes="(min-width: 640px) 160px, 50vw"
                  className="object-cover"
                />
              </div>
              <div className="flex flex-wrap items-center justify-between gap-x-3 text-sm">
                {index === 0 ? (
                  <span className="py-3 font-semibold">대표 사진</span>
                ) : (
                  <button
                    type="button"
                    disabled={busy}
                    aria-label={`사진 ${index + 1} 대표로 지정`}
                    onClick={() => change(`${id}/main`, "PUT", "대표 사진을 바꿨습니다.")}
                    className="min-h-11 cursor-pointer underline underline-offset-4 hover:text-cobalt"
                  >
                    대표로 지정
                  </button>
                )}
                <button
                  type="button"
                  disabled={busy}
                  aria-label={`사진 ${index + 1} 삭제`}
                  onClick={() => {
                    if (window.confirm("이 사진을 삭제할까요?")) change(id, "DELETE", "사진을 삭제했습니다.");
                  }}
                  className="min-h-11 cursor-pointer underline underline-offset-4 hover:text-alert"
                >
                  삭제
                </button>
              </div>
            </li>
          ))}
        </ul>
      )}
      <label className="mt-4 block">
        사진 추가 ({imageIds.length}/{MAX_PHOTOS}장)
        <input
          type="file"
          accept="image/jpeg,image/png,image/webp"
          multiple
          disabled={busy || full}
          onChange={add}
          className="mt-1.5 block w-full border border-line bg-white p-3 text-base"
        />
      </label>
      <ResultText result={busy ? { ok: true, text: "처리하는 중입니다" } : result} />
    </section>
  );
}
