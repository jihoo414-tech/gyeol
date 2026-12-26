"use client";

import Link from "next/link";
import { useCallback, useEffect, useState } from "react";
import { ErrorText } from "@/components/error-text";
import { FilterButtons } from "@/components/filter-buttons";
import { LoadState } from "@/components/member-data";
import { Pager } from "@/components/pager";
import { useSession } from "@/components/session";
import { useApiData } from "@/components/use-api-data";
import { api } from "@/lib/client-api";
import { koreanDateTime } from "@/lib/format";
import { REVIEW_SORTS, type MyReview, type ProductReviews, type ReviewSort } from "@/lib/types";
import { MyReviewBox } from "./my-review-box";
import { ReviewPhotos, Stars } from "./review-content";

export function Reviews({ productId }: { productId: number }) {
  const { member } = useSession();
  const memberId = member?.id;
  const [page, setPage] = useState(0);
  const [sort, setSort] = useState<ReviewSort>("NEWEST");
  const { data, error, load } = useApiData<ProductReviews>(
    `/api/products/${productId}/reviews?sort=${sort}&page=${page}`,
  );
  const [mine, setMine] = useState<MyReview | null>(null);

  const loadMine = useCallback(async () => {
    try {
      setMine(memberId ? await api<MyReview>(`/api/reviews/mine?productId=${productId}`) : null);
    } catch {
      // 내 리뷰를 확인하지 못해도 다른 사람의 리뷰는 볼 수 있습니다.
      setMine(null);
    }
  }, [productId, memberId]);

  useEffect(() => {
    // eslint-disable-next-line react-hooks/set-state-in-effect -- 로그인 상태가 바뀌면 다시 확인합니다.
    void loadMine();
  }, [loadMine]);

  async function changed() {
    // 첫 페이지가 아니면 setPage가 목록을 다시 불러옵니다.
    await Promise.all([loadMine(), page === 0 ? load() : setPage(0)]);
  }

  return (
    <section id="reviews" aria-labelledby="reviews-title" className="scroll-mt-6 border-t border-ink pt-8 md:col-span-2">
      <div className="flex flex-wrap items-baseline gap-x-4">
        <h2 id="reviews-title" className="font-display text-2xl font-bold">
          리뷰{data && ` ${data.reviews.totalItems}`}
        </h2>
        {data?.averageRating != null && (
          <p>
            평균 <strong>{data.averageRating.toFixed(1)}</strong>점
          </p>
        )}
      </div>

      {member === null && (
        <p className="mt-4 text-sm text-muted">
          구매한 상품이라면{" "}
          <Link href={`/login?next=/products/${productId}`} className="text-cobalt underline underline-offset-4">
            로그인
          </Link>
          하고 리뷰를 쓸 수 있습니다.
        </p>
      )}
      {mine && !mine.purchased && !mine.review && <p className="mt-4 text-sm text-muted">구매한 회원만 리뷰를 쓸 수 있습니다.</p>}
      {mine && (mine.purchased || mine.review) && (
        <MyReviewBox productId={productId} review={mine.review} onChange={changed} />
      )}

      {data && data.reviews.totalItems > 1 && (
        <FilterButtons
          label="리뷰 정렬"
          items={REVIEW_SORTS}
          value={sort}
          onChange={(next) => {
            setSort(next);
            setPage(0);
          }}
        />
      )}
      {data && <ErrorText className="mt-4">{error}</ErrorText>}
      {!data ? (
        <LoadState error={error} />
      ) : data.reviews.totalItems === 0 ? (
        <p className="py-10 text-muted">아직 리뷰가 없습니다.</p>
      ) : (
        <ul className={`border-t border-line ${data.reviews.totalItems > 1 ? "mt-2" : "mt-6"}`}>
          {data.reviews.items.map((review) => (
            <li key={review.id} className="border-b border-line py-5">
              <p className="flex flex-wrap items-center gap-x-3 text-sm text-muted">
                <Stars rating={review.rating} />
                <span>{review.author}</span>
                <time dateTime={review.createdAt}>{koreanDateTime(review.createdAt)}</time>
              </p>
              <p className="mt-2 max-w-prose leading-relaxed wrap-anywhere whitespace-pre-line">{review.content}</p>
              <ReviewPhotos imageIds={review.imageIds} />
            </li>
          ))}
        </ul>
      )}
      {data && <Pager label="리뷰 페이지" page={page} totalPages={data.reviews.totalPages} onChange={setPage} />}
    </section>
  );
}
