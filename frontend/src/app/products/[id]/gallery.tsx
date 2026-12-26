"use client";

import Image from "next/image";
import { useState } from "react";
import { imageSrc } from "@/lib/types";

/** 사진이 한 장 이상 있을 때만 씁니다. 아래 작은 사진을 누르면 크게 보입니다. */
export function Gallery({ name, imageIds }: { name: string; imageIds: string[] }) {
  const [picked, setPicked] = useState(0);
  const index = Math.min(picked, imageIds.length - 1);
  return (
    <div>
      <div className="relative aspect-square overflow-hidden bg-white md:aspect-[5/6]">
        <Image
          key={imageIds[index]}
          src={imageSrc(imageIds[index])}
          alt={`${name} 사진 ${index + 1}`}
          fill
          loading="eager"
          fetchPriority="high"
          sizes="(min-width: 1152px) 580px, (min-width: 768px) 52vw, 100vw"
          className="object-cover"
        />
      </div>
      {imageIds.length > 1 && (
        <ul aria-label="상품 사진" className="mt-3 flex flex-wrap gap-2">
          {imageIds.map((id, i) => (
            <li key={id}>
              <button
                type="button"
                aria-label={`사진 ${i + 1} 크게 보기`}
                aria-current={i === index}
                onClick={() => setPicked(i)}
                className="relative block h-20 w-16 cursor-pointer overflow-hidden bg-white aria-[current=true]:outline-2 aria-[current=true]:outline-offset-2 aria-[current=true]:outline-ink"
              >
                <Image src={imageSrc(id)} alt="" fill sizes="64px" className="object-cover" />
              </button>
            </li>
          ))}
        </ul>
      )}
    </div>
  );
}
