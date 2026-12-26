import Image from "next/image";
import { imageSrc } from "@/lib/types";

export function Stars({ rating }: { rating: number }) {
  return (
    <span role="img" aria-label={`5점 만점에 ${rating}점`} className="tracking-wider text-cobalt">
      {"★".repeat(rating)}
      <span className="text-line">{"★".repeat(5 - rating)}</span>
    </span>
  );
}

/** 누르면 새 탭에서 원래 크기로 보입니다. */
export function ReviewPhotos({ imageIds }: { imageIds: string[] }) {
  if (imageIds.length === 0) return null;
  return (
    <div role="group" aria-label="리뷰 사진" className="mt-3 flex flex-wrap gap-2">
      {imageIds.map((id, i) => (
        <a
          key={id}
          href={imageSrc(id)}
          target="_blank"
          rel="noreferrer"
          className="relative block size-24 overflow-hidden bg-white"
        >
          <Image src={imageSrc(id)} alt={`리뷰 사진 ${i + 1} 크게 보기`} fill sizes="96px" className="object-cover" />
        </a>
      ))}
    </div>
  );
}
