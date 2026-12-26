"use client";

import Link from "next/link";
import { useCallback, useEffect, useRef, useState, type FormEvent } from "react";
import { LoadState } from "@/components/member-data";
import { Pager } from "@/components/pager";
import { useSession } from "@/components/session";
import { api, errorMessage } from "@/lib/client-api";
import { orderDate, REVIEW_SORTS, type MyReview, type ProductReviews, type Review, type ReviewSort } from "@/lib/types";

const RATINGS = [1, 2, 3, 4, 5];

function Stars({ rating }: { rating: number }) {
  return (
    <span role="img" aria-label={`5점 만점에 ${rating}점`} className="tracking-wider text-cobalt">
      {"★".repeat(rating)}
      <span className="text-line">{"★".repeat(5 - rating)}</span>
    </span>
  );
}

export function Reviews({ productId }: { productId: number }) {
  const { member } = useSession();
  const memberId = member?.id;
  const [page, setPage] = useState(0);
  const [sort, setSort] = useState<ReviewSort>("NEWEST");
  const lastRequest = useRef(0);
  const [data, setData] = useState<ProductReviews>();
  const [mine, setMine] = useState<MyReview | null>(null);
  const [error, setError] = useState("");

  const load = useCallback(async () => {
    // 정렬을 빠르게 바꾸면 응답 순서가 뒤바뀔 수 있어 마지막 요청의 결과만 씁니다.
    const request = ++lastRequest.current;
    try {
      const next = await api<ProductReviews>(`/api/products/${productId}/reviews?sort=${sort}&page=${page}`);
      if (request !== lastRequest.current) return;
      setData(next);
      setError("");
    } catch (e) {
      if (request === lastRequest.current) setError(errorMessage(e));
    }
  }, [productId, sort, page]);

  const loadMine = useCallback(async () => {
    try {
      setMine(memberId ? await api<MyReview>(`/api/reviews/mine?productId=${productId}`) : null);
    } catch {
      // 내 리뷰를 확인하지 못해도 다른 사람의 리뷰는 볼 수 있습니다.
      setMine(null);
    }
  }, [productId, memberId]);

  useEffect(() => {
    // eslint-disable-next-line react-hooks/set-state-in-effect -- 응답을 받은 뒤에만 상태를 바꿉니다.
    void load();
  }, [load]);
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
        <MyReviewBox key={mine.review?.id ?? "new"} productId={productId} review={mine.review} onChange={changed} />
      )}

      {data && data.reviews.totalItems > 1 && (
        <div role="group" aria-label="리뷰 정렬" className="mt-6 flex flex-wrap gap-x-5 text-sm">
          {REVIEW_SORTS.map((s) => (
            <button
              key={s.value}
              type="button"
              aria-pressed={s.value === sort}
              className="min-h-11 cursor-pointer text-muted hover:text-cobalt aria-pressed:font-semibold aria-pressed:text-ink"
              onClick={() => {
                setSort(s.value);
                setPage(0);
              }}
            >
              {s.label}
            </button>
          ))}
        </div>
      )}
      {error && data && (
        <p role="alert" className="mt-4 text-alert">
          {error}
        </p>
      )}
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
                <time dateTime={review.createdAt}>{orderDate(review.createdAt)}</time>
              </p>
              <p className="mt-2 max-w-prose leading-relaxed wrap-anywhere whitespace-pre-line">{review.content}</p>
            </li>
          ))}
        </ul>
      )}
      {data && <Pager label="리뷰 페이지" page={page} totalPages={data.reviews.totalPages} onChange={setPage} />}
    </section>
  );
}

function MyReviewBox({
  productId,
  review,
  onChange,
}: {
  productId: number;
  review: Review | null;
  onChange: () => Promise<void>;
}) {
  const [editing, setEditing] = useState(false);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState("");

  async function run(action: () => Promise<unknown>) {
    setBusy(true);
    setError("");
    try {
      await action();
      await onChange();
      setEditing(false);
    } catch (e) {
      setError(errorMessage(e));
    } finally {
      setBusy(false);
    }
  }

  function submit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    const form = new FormData(event.currentTarget);
    const body = { rating: Number(form.get("rating")), content: form.get("content") };
    void run(() =>
      review
        ? api(`/api/reviews/${review.id}`, "PUT", body)
        : api("/api/reviews", "POST", { ...body, productId }),
    );
  }

  const alert = error && (
    <p role="alert" className="mt-3 text-alert">
      {error}
    </p>
  );
  const textButton = "min-h-11 cursor-pointer text-sm underline underline-offset-4";

  if (review && !editing) {
    return (
      <div className="mt-6 bg-white p-5">
        <h3 className="font-semibold">내가 쓴 리뷰</h3>
        <p className="mt-2 text-sm">
          <Stars rating={review.rating} />
        </p>
        <p className="mt-1 max-w-prose leading-relaxed wrap-anywhere whitespace-pre-line">{review.content}</p>
        <div className="mt-2 flex gap-4">
          <button type="button" className={`${textButton} hover:text-cobalt`} disabled={busy} onClick={() => setEditing(true)}>
            수정
          </button>
          <button
            type="button"
            className={`${textButton} text-muted hover:text-alert`}
            disabled={busy}
            onClick={() => {
              if (window.confirm("리뷰를 삭제할까요?")) void run(() => api(`/api/reviews/${review.id}`, "DELETE"));
            }}
          >
            삭제
          </button>
        </div>
        {alert}
      </div>
    );
  }

  return (
    <form onSubmit={submit} className="mt-6 max-w-2xl bg-white p-5">
      <h3 className="font-semibold">{review ? "리뷰 수정" : "리뷰 쓰기"}</h3>
      <fieldset className="mt-3">
        <legend className="text-sm">별점</legend>
        <div className="mt-1.5 flex flex-wrap gap-2">
          {RATINGS.map((rating) => (
            <label
              key={rating}
              className="grid min-h-11 min-w-14 cursor-pointer place-items-center border border-line px-3 has-checked:border-ink has-checked:bg-ink has-checked:text-white has-focus-visible:outline-2 has-focus-visible:outline-offset-2 has-focus-visible:outline-cobalt"
            >
              <input
                type="radio"
                name="rating"
                value={rating}
                required
                defaultChecked={rating === review?.rating}
                className="sr-only"
              />
              {rating}점
            </label>
          ))}
        </div>
      </fieldset>
      <label className="mt-4 block text-sm">
        내용
        <textarea
          name="content"
          required
          maxLength={1000}
          rows={4}
          defaultValue={review?.content}
          placeholder="사이즈와 촉감은 어땠나요?"
          className="mt-1.5 block w-full border border-line p-3 text-base"
        />
      </label>
      {alert}
      <div className="mt-4 flex items-center gap-4">
        <button className="btn" disabled={busy}>
          {review ? "수정하기" : "등록하기"}
        </button>
        {review && (
          <button type="button" className={textButton} disabled={busy} onClick={() => setEditing(false)}>
            취소
          </button>
        )}
      </div>
    </form>
  );
}
