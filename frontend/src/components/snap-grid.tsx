import Image from "next/image";
import Link from "next/link";
import { imageSrc, type Snap } from "@/lib/types";

export function SnapGrid({ snaps }: { snaps: Snap[] }) {
  return (
    <ul className="grid grid-cols-2 gap-x-4 gap-y-8 md:grid-cols-3 lg:grid-cols-4">
      {snaps.map((snap) => (
        <li key={snap.id}>
          <Link href={`/snaps/${snap.id}`} className="group block">
            <div className="relative aspect-[3/4] overflow-hidden bg-line/50">
              <Image
                src={imageSrc(snap.imageId)}
                alt={`${snap.author}의 코디`}
                fill
                sizes="(min-width: 1152px) 270px, (min-width: 1024px) 25vw, (min-width: 768px) 33vw, 50vw"
                className="object-cover"
              />
              {snap.hidden && (
                <span className="absolute top-0 left-0 bg-ink px-3 py-1.5 text-sm font-semibold text-white">숨겨짐</span>
              )}
            </div>
            <p className="mt-3 flex justify-between gap-2 text-sm">
              <span className="underline-offset-4 group-hover:underline">{snap.author}</span>
              <span className="text-muted tabular-nums">좋아요 {snap.likeCount.toLocaleString("ko-KR")}</span>
            </p>
          </Link>
        </li>
      ))}
    </ul>
  );
}
