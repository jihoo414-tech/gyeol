"use client";

import Link from "next/link";
import { useCallback, useEffect, useRef, useState, type FormEvent } from "react";
import { LoadState } from "@/components/member-data";
import { Pager } from "@/components/pager";
import { QuestionContent } from "@/components/question-content";
import { useSession } from "@/components/session";
import { api, errorMessage } from "@/lib/client-api";
import type { Page, Question } from "@/lib/types";

const textButton = "min-h-11 cursor-pointer text-sm underline underline-offset-4";

export function Questions({ productId }: { productId: number }) {
  const { member } = useSession();
  /** undefined는 로그인 확인 중입니다. */
  const viewer = member && member.id;
  const [page, setPage] = useState(0);
  const lastRequest = useRef(0);
  const [data, setData] = useState<Page<Question>>();
  const [loadError, setLoadError] = useState("");
  const [writing, setWriting] = useState(false);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState("");

  const load = useCallback(async () => {
    // 로그인한 회원에 따라 볼 수 있는 비밀글이 달라 로그인 확인을 기다립니다.
    if (viewer === undefined) return;
    const request = ++lastRequest.current;
    try {
      const next = await api<Page<Question>>(`/api/products/${productId}/questions?page=${page}`);
      if (request !== lastRequest.current) return;
      setData(next);
      setLoadError("");
    } catch (e) {
      if (request === lastRequest.current) setLoadError(errorMessage(e));
    }
  }, [productId, page, viewer]);

  useEffect(() => {
    // eslint-disable-next-line react-hooks/set-state-in-effect -- 응답을 받은 뒤에만 상태를 바꿉니다.
    void load();
  }, [load]);

  async function run(action: () => Promise<unknown>) {
    setBusy(true);
    setError("");
    try {
      await action();
      setWriting(false);
      // 첫 페이지가 아니면 setPage가 목록을 다시 불러옵니다.
      await (page === 0 ? load() : setPage(0));
    } catch (e) {
      setError(errorMessage(e));
    } finally {
      setBusy(false);
    }
  }

  function submit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    const form = new FormData(event.currentTarget);
    void run(() =>
      api("/api/questions", "POST", {
        productId,
        content: form.get("content"),
        secret: form.get("secret") !== null,
      }),
    );
  }

  return (
    <section
      id="questions"
      aria-labelledby="questions-title"
      className="scroll-mt-6 border-t border-ink pt-8 md:col-span-2"
    >
      <div className="flex flex-wrap items-baseline justify-between gap-x-4">
        <h2 id="questions-title" className="font-display text-2xl font-bold">
          상품 문의{data && ` ${data.totalItems}`}
        </h2>
        {member && (
          <Link href="/questions" className="py-2 text-sm underline underline-offset-4 hover:text-cobalt">
            내 문의 보기
          </Link>
        )}
      </div>

      {member === null && (
        <p className="mt-4 text-sm text-muted">
          <Link href={`/login?next=/products/${productId}`} className="text-cobalt underline underline-offset-4">
            로그인
          </Link>
          하면 구매하지 않아도 문의할 수 있습니다.
        </p>
      )}
      {member && !writing && (
        <button
          type="button"
          className="btn mt-4"
          disabled={busy}
          onClick={() => {
            setError("");
            setWriting(true);
          }}
        >
          문의하기
        </button>
      )}
      {member && writing && (
        <form onSubmit={submit} className="mt-6 max-w-2xl bg-white p-5">
          <h3 className="font-semibold">문의 쓰기</h3>
          <label className="mt-3 block text-sm">
            문의 내용
            <textarea
              name="content"
              required
              maxLength={1000}
              rows={4}
              placeholder="사이즈, 소재, 입고 일정처럼 궁금한 점을 적어 주세요."
              className="mt-1.5 block w-full border border-line p-3 text-base"
            />
          </label>
          <label className="mt-2 flex min-h-11 cursor-pointer items-center gap-2 text-sm">
            <input type="checkbox" name="secret" className="size-5 accent-cobalt" />
            비밀글로 쓰기 (나와 관리자만 볼 수 있습니다)
          </label>
          <div className="mt-4 flex items-center gap-4">
            <button className="btn" disabled={busy}>
              등록하기
            </button>
            <button type="button" className={textButton} disabled={busy} onClick={() => setWriting(false)}>
              취소
            </button>
          </div>
        </form>
      )}
      {(error || (loadError && data)) && (
        <p role="alert" className="mt-4 text-alert">
          {error || loadError}
        </p>
      )}

      {!data ? (
        <LoadState error={loadError} />
      ) : data.totalItems === 0 ? (
        <p className="py-10 text-muted">아직 문의가 없습니다.</p>
      ) : (
        <ul className="mt-6 border-t border-line">
          {data.items.map((question) => (
            <li key={question.id} className="border-b border-line py-5">
              <QuestionContent question={question} />
              {question.mine && (
                <button
                  type="button"
                  className={`${textButton} mt-1 text-muted hover:text-alert`}
                  disabled={busy}
                  onClick={() => {
                    if (window.confirm("문의를 삭제할까요? 답변도 함께 지워집니다.")) {
                      void run(() => api(`/api/questions/${question.id}`, "DELETE"));
                    }
                  }}
                >
                  삭제
                </button>
              )}
            </li>
          ))}
        </ul>
      )}
      {data && <Pager label="문의 페이지" page={page} totalPages={data.totalPages} onChange={setPage} />}
    </section>
  );
}
