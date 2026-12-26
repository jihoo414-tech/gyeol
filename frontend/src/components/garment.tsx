import Image from "next/image";
import type { ReactNode } from "react";
import { imageSrc, type Category, type Product } from "@/lib/types";

/** 직물의 결을 흉내 낸 무늬 네 가지 */
const WEAVES: { size: number; path: string }[] = [
  { size: 6, path: "M0 6 6 0" },
  { size: 5, path: "M2.5 0V5" },
  { size: 8, path: "M0 2h4M4 6h4" },
  { size: 10, path: "M0 5 5 0 10 5M0 10 5 5 10 10" },
];

const SHAPES: Record<Category, { body: string; detail: ReactNode }> = {
  TOP: {
    body: "M72 42 38 58 14 122 42 134 54 104V204H146V104L158 134 186 122 162 58 128 42C120 58 80 58 72 42Z",
    detail: <path d="M72 42C80 66 120 66 128 42M54 104 58 78M146 104 142 78M54 194H146" />,
  },
  OUTER: {
    body: "M74 30 40 46 18 176 46 182 54 116V216H146V116L154 182 182 176 160 46 126 30 100 44Z",
    detail: (
      <>
        <path d="M100 44V216M74 30 84 74 100 60 116 74 126 30M64 150H86V178H64ZM114 150H136V178H114Z" />
        <path d="M107 92h.1M107 122h.1M107 196h.1" strokeWidth="6" />
      </>
    ),
  },
  PANTS: {
    body: "M62 26H138L156 216H110L100 98 90 216H44Z",
    detail: <path d="M60 40H140M100 26V98M66 40 58 70M134 40 142 70M78 60 70 214M122 60 130 214" />,
  },
  SHOES: {
    body: "M30 100C44 112 64 112 78 92L124 130C140 140 176 138 182 160V178H24V132Z",
    detail: (
      <>
        <path d="M24 164H182M88 100 76 114M100 110 88 124M112 120 100 134M30 128 62 124 78 92" />
        <path d="M24 172H182" strokeWidth="9" />
      </>
    ),
  },
  BAG: {
    body: "M36 96H164L174 206H26Z",
    detail: <path d="M68 96V72C68 26 132 26 132 72V96M34 118H166M68 96V136M132 96V136M100 118V132" strokeWidth="4" />,
  },
};

export function Garment({
  category,
  color,
  seed,
  className = "",
}: {
  category: Category;
  color: string;
  seed: number;
  className?: string;
}) {
  const weaveIndex = seed % WEAVES.length;
  const weave = WEAVES[weaveIndex];
  const id = `weave-${color.slice(1)}-${weaveIndex}`;
  const { body, detail } = SHAPES[category];
  const shade = `color-mix(in oklab, ${color} 55%, #17202b)`;
  return (
    <svg viewBox="0 0 200 240" aria-hidden="true" className={className}>
      <defs>
        <pattern id={id} width={weave.size} height={weave.size} patternUnits="userSpaceOnUse">
          <path d={weave.path} fill="none" stroke={shade} strokeWidth="0.9" opacity="0.5" />
        </pattern>
      </defs>
      <path d={body} fill={color} />
      <path d={body} fill={`url(#${id})`} />
      <g fill="none" stroke={shade} strokeWidth="2" strokeLinejoin="round" strokeLinecap="round">
        <path d={body} />
        {detail}
      </g>
    </svg>
  );
}

/** 사진이 있으면 사진을, 없으면 색을 입힌 그림을 보여 줍니다. 옆에 상품 이름이 함께 있는 자리에만 씁니다. */
export function GarmentTile({
  product: { id, category, colorHex, imageId },
  sizes,
  className = "",
}: {
  product: Pick<Product, "id" | "category" | "colorHex" | "imageId">;
  /** 화면에 보이는 너비. next/image의 sizes와 같습니다. */
  sizes: string;
  className?: string;
}) {
  if (imageId) {
    return (
      <div className={`relative overflow-hidden bg-white ${className}`}>
        <Image src={imageSrc(imageId)} alt="" fill sizes={sizes} className="object-cover" />
      </div>
    );
  }
  return (
    <div
      className={`grid place-items-center overflow-hidden ${className}`}
      style={{ background: `color-mix(in oklab, ${colorHex} 16%, white)` }}
    >
      <Garment category={category} color={colorHex} seed={id} className="h-[82%] w-[82%]" />
    </div>
  );
}
