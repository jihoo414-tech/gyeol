"use client";

import Image from "next/image";
import { useState, type FormEvent } from "react";
import { ErrorText } from "@/components/error-text";
import { useAction } from "@/components/use-action";
import { api, ApiError, errorMessage } from "@/lib/client-api";
import { photoForm } from "@/lib/photo";
import { imageSrc, type Review } from "@/lib/types";
import { ReviewPhotos, Stars } from "./review-content";

const RATINGS = [1, 2, 3, 4, 5];
const MAX_PHOTOS = 5;

/** 내가 쓴 리뷰와 그 수정 양식. 아직 쓰지 않았으면 새로 쓰는 양식을 보여 줍니다. */
export function MyReviewBox({
  productId,
  review,
  onChange,
}: {
  productId: number;
  review: Review | null;
  onChange: () => Promise<void>;
}) {
  const [editing, setEditing] = useState(false);
  const { busy, error, run } = useAction();

  const change = (action: () => Promise<unknown>) =>
    run(async () => {
      await action();
      await onChange();
      setEditing(false);
    });

  function submit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    const form = new FormData(event.currentTarget);
    const body = { rating: Number(form.get("rating")), content: form.get("content") };
    const removed = form.getAll("remove");
    // 파일을 고르지 않으면 이름 없는 빈 파일이 하나 들어 있습니다.
    const files = form.getAll("photos").filter((f): f is File => f instanceof File && f.name !== "");
    void change(async () => {
      if ((review?.imageIds.length ?? 0) - removed.length + files.length > MAX_PHOTOS) {
        throw new ApiError(0, `사진은 ${MAX_PHOTOS}장까지 넣을 수 있습니다.`);
      }
      // 사진이 아닌 파일이 있으면 리뷰를 저장하기 전에 알려 줍니다.
      const photos = [];
      for (const file of files) photos.push(await photoForm(file));

      let id = review?.id;
      if (id) await api(`/api/reviews/${id}`, "PUT", body);
      else id = (await api<{ id: number }>("/api/reviews", "POST", { ...body, productId })).id;
      try {
        for (const imageId of removed) await api(`/api/reviews/${id}/images/${imageId}`, "DELETE");
        // 고른 순서대로 보이도록 한 장씩 올립니다.
        for (const photo of photos) await api(`/api/reviews/${id}/images`, "POST", photo);
      } catch (e) {
        // 리뷰는 이미 저장됐으므로 저장된 모습을 보여 주고 사진만 다시 고르게 합니다.
        await onChange();
        setEditing(false);
        throw new ApiError(0, `리뷰는 저장했지만 사진을 모두 반영하지 못했습니다. ${errorMessage(e)}`);
      }
    });
  }

  const alert = <ErrorText className="mt-3">{error}</ErrorText>;

  if (review && !editing) {
    return (
      <div className="mt-6 bg-white p-5">
        <h3 className="font-semibold">내가 쓴 리뷰</h3>
        <p className="mt-2 text-sm">
          <Stars rating={review.rating} />
        </p>
        <p className="mt-1 max-w-prose leading-relaxed wrap-anywhere whitespace-pre-line">{review.content}</p>
        <ReviewPhotos imageIds={review.imageIds} />
        <div className="mt-2 flex gap-4">
          <button type="button" className="text-btn hover:text-cobalt" disabled={busy} onClick={() => setEditing(true)}>
            수정
          </button>
          <button
            type="button"
            className="text-btn text-muted hover:text-alert"
            disabled={busy}
            onClick={() => {
              if (window.confirm("리뷰를 삭제할까요?")) void change(() => api(`/api/reviews/${review.id}`, "DELETE"));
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
      {review && review.imageIds.length > 0 && (
        <fieldset className="mt-4">
          <legend className="text-sm">올린 사진</legend>
          <div className="mt-1.5 flex flex-wrap gap-3">
            {review.imageIds.map((id, i) => (
              <label key={id} className="cursor-pointer text-sm has-checked:text-alert">
                <span className="relative block size-24 overflow-hidden">
                  <Image src={imageSrc(id)} alt="" fill sizes="96px" className="object-cover" />
                </span>
                <span className="flex min-h-11 items-center gap-1.5">
                  <input type="checkbox" name="remove" value={id} aria-label={`사진 ${i + 1} 삭제`} />
                  삭제
                </span>
              </label>
            ))}
          </div>
        </fieldset>
      )}
      <label className="mt-4 block text-sm">
        사진 추가 (모두 {MAX_PHOTOS}장까지)
        <input
          type="file"
          name="photos"
          accept="image/jpeg,image/png,image/webp"
          multiple
          className="mt-1.5 block w-full border border-line p-3 text-base"
        />
      </label>
      {alert}
      <div className="mt-4 flex items-center gap-4">
        <button className="btn" disabled={busy}>
          {review ? "수정하기" : "등록하기"}
        </button>
        {review && (
          <button type="button" className="text-btn" disabled={busy} onClick={() => setEditing(false)}>
            취소
          </button>
        )}
      </div>
    </form>
  );
}
