"use client";

import Image from "next/image";
import Link from "next/link";
import { useRouter } from "next/navigation";
import { ErrorText } from "@/components/error-text";
import { GarmentTile } from "@/components/garment";
import { LoadState } from "@/components/member-data";
import { Price } from "@/components/product-card";
import { TimeSaleLabel } from "@/components/time-sale";
import { useSession } from "@/components/session";
import { useAction } from "@/components/use-action";
import { useApiData } from "@/components/use-api-data";
import { api, loginHref, needsLogin } from "@/lib/client-api";
import { koreanDateTime } from "@/lib/format";
import { imageSrc, type SnapDetail } from "@/lib/types";
import { ReportBox } from "./report-box";

export function SnapView({ id }: { id: string }) {
  const router = useRouter();
  const { member } = useSession();
  /** undefined는 로그인 확인 중입니다. */
  const viewer = member && member.id;
  const { data, error, load } = useApiData<SnapDetail>(viewer === undefined ? null : `/api/snaps/${id}`, {
    reloadKey: viewer,
  });
  const { busy, error: actionError, run } = useAction();

  if (!data) return <LoadState error={error} />;
  const { snap, products } = data;

  const toggleLike = () =>
    run(async () => {
      try {
        await api(`/api/snaps/${id}/like`, data.liked ? "DELETE" : "PUT");
        await load();
      } catch (e) {
        if (!needsLogin(e)) throw e;
        router.push(loginHref());
      }
    });

  function remove() {
    if (!window.confirm("스냅을 삭제할까요? 사진과 좋아요도 함께 지워집니다.")) return;
    void run(async () => {
      await api(`/api/snaps/${id}`, "DELETE");
      router.replace("/snaps/mine");
    });
  }

  return (
    <article className="grid gap-8 md:grid-cols-[1.2fr_1fr] md:gap-16">
      <div className="relative aspect-[3/4] self-start bg-white">
        <Image
          src={imageSrc(snap.imageId)}
          alt={`${snap.author}의 코디`}
          fill
          loading="eager"
          fetchPriority="high"
          sizes="(min-width: 1152px) 580px, (min-width: 768px) 52vw, 100vw"
          className="object-contain"
        />
      </div>
      <div>
        <Link href="/snaps" className="text-sm text-muted underline underline-offset-4 hover:text-cobalt">
          스냅
        </Link>
        {snap.hidden && (
          <p className="mt-4 bg-white p-4 font-semibold">
            관리자가 숨긴 스냅입니다. 올린 사람과 관리자만 볼 수 있습니다.
          </p>
        )}
        <h1 className="mt-3 font-display text-3xl font-bold">{snap.author}의 코디</h1>
        <p className="mt-2 text-sm text-muted">
          <time dateTime={data.createdAt}>{koreanDateTime(data.createdAt)}</time>
        </p>
        {data.content && (
          <p className="mt-5 max-w-prose leading-relaxed wrap-anywhere whitespace-pre-line">{data.content}</p>
        )}
        <div className="mt-5 flex flex-wrap items-center gap-x-5">
          <button
            type="button"
            aria-pressed={data.liked}
            disabled={busy}
            onClick={toggleLike}
            className="min-h-11 cursor-pointer border border-ink bg-white px-5 font-semibold tabular-nums hover:border-cobalt hover:text-cobalt aria-pressed:border-cobalt aria-pressed:bg-cobalt aria-pressed:text-white"
          >
            좋아요 {snap.likeCount.toLocaleString("ko-KR")}
          </button>
          {data.mine && (
            <button type="button" className="text-btn text-muted hover:text-alert" disabled={busy} onClick={remove}>
              삭제
            </button>
          )}
        </div>
        <ErrorText className="mt-3">{actionError || error}</ErrorText>

        <section aria-labelledby="snap-products-title" className="mt-8 border-t border-ink pt-6">
          <h2 id="snap-products-title" className="font-display text-2xl font-bold">
            사진 속 상품
          </h2>
          {products.length === 0 ? (
            <p className="mt-4 text-muted">연결한 상품을 지금은 판매하지 않습니다.</p>
          ) : (
            <ul className="mt-4">
              {products.map((product) => (
                <li key={product.id} className="border-b border-line">
                  <Link href={`/products/${product.id}`} className="group flex items-center gap-4 py-4">
                    <GarmentTile product={product} sizes="80px" className="h-24 w-20 shrink-0" />
                    <div className="min-w-0">
                      <p className="text-sm text-muted">{product.brand}</p>
                      <p className="mb-1 wrap-anywhere underline-offset-4 group-hover:underline">{product.name}</p>
                      <Price product={product} />
                      {product.timeSale && <TimeSaleLabel endsAt={product.timeSale.endsAt} className="mt-1" />}
                    </div>
                  </Link>
                </li>
              ))}
            </ul>
          )}
        </section>
        {member && !data.mine && <ReportBox snapId={id} reported={data.reported} onReported={load} />}
      </div>
    </article>
  );
}
