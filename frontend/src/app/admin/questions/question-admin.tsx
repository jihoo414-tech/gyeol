"use client";

import { useState } from "react";
import { LoadState, useMemberData } from "@/components/member-data";
import { Pager } from "@/components/pager";
import { QuestionContent } from "@/components/question-content";
import { QuestionProduct } from "@/components/question-product";
import { api } from "@/lib/client-api";
import type { Page, ProductQuestion } from "@/lib/types";
import { ResultText } from "../result-text";
import { useAction } from "../use-action";

const FILTERS = [
  { value: "false", label: "답변 대기" },
  { value: "true", label: "답변 완료" },
  { value: "", label: "전체" },
];

export function QuestionAdmin() {
  const [answered, setAnswered] = useState("false");
  const [page, setPage] = useState(0);
  const params = new URLSearchParams({ page: String(page), ...(answered && { answered }) });
  const { data, error, load } = useMemberData<Page<ProductQuestion>>(`/api/admin/questions?${params}`);
  const { busy, result, run } = useAction();
  /** 답변을 고치는 중인 문의 id */
  const [editing, setEditing] = useState<number | null>(null);

  function save(id: number, answer: FormDataEntryValue | null) {
    void run(async () => {
      try {
        await api(`/api/admin/questions/${id}/answer`, "PUT", { answer });
        setEditing(null);
      } finally {
        // 마지막 페이지의 하나 남은 문의에 답하면 그 페이지가 없어지므로 앞 페이지로 갑니다.
        if (answered === "false" && page > 0 && data?.items.length === 1) setPage(page - 1);
        // 고객이 먼저 지웠을 수도 있으니 실패해도 목록을 새로 읽습니다.
        else await load();
      }
    }, "답변을 저장했습니다.");
  }

  return (
    <>
      <h1 className="font-display text-4xl font-bold">문의 관리</h1>
      <div role="group" aria-label="답변 상태" className="mt-6 flex flex-wrap gap-x-5 text-sm">
        {FILTERS.map((filter) => (
          <button
            key={filter.value}
            type="button"
            aria-pressed={filter.value === answered}
            onClick={() => {
              setAnswered(filter.value);
              setPage(0);
              setEditing(null);
            }}
            className="min-h-11 cursor-pointer text-muted hover:text-cobalt aria-pressed:font-semibold aria-pressed:text-ink"
          >
            {filter.label}
          </button>
        ))}
      </div>
      <ResultText result={result} />
      {error && data && (
        <p role="alert" className="text-alert">
          {error}
        </p>
      )}
      {!data ? (
        <LoadState error={error} />
      ) : data.items.length === 0 ? (
        <p className="py-10 text-muted">해당하는 문의가 없습니다.</p>
      ) : (
        <ul className="mt-2 border-t border-ink">
          {data.items.map((item) => {
            const { question } = item;
            const open = !question.answered || editing === question.id;
            return (
              <li key={question.id} className="border-b border-line py-5">
                <QuestionProduct item={item} />
                <QuestionContent question={question} />
                {open ? (
                  <form
                    className="mt-4 max-w-2xl"
                    onSubmit={(event) => {
                      event.preventDefault();
                      save(question.id, new FormData(event.currentTarget).get("answer"));
                    }}
                  >
                    <label className="block text-sm">
                      답변
                      <textarea
                        name="answer"
                        required
                        maxLength={1000}
                        rows={3}
                        defaultValue={question.answer ?? ""}
                        className="mt-1.5 block w-full border border-line bg-white p-3 text-base"
                      />
                    </label>
                    <div className="mt-3 flex items-center gap-4">
                      <button className="btn" disabled={busy}>
                        {question.answered ? "답변 수정하기" : "답변 등록하기"}
                      </button>
                      {question.answered && (
                        <button
                          type="button"
                          className="min-h-11 cursor-pointer text-sm underline underline-offset-4"
                          disabled={busy}
                          onClick={() => setEditing(null)}
                        >
                          취소
                        </button>
                      )}
                    </div>
                  </form>
                ) : (
                  <button
                    type="button"
                    className="mt-1 min-h-11 cursor-pointer text-sm underline underline-offset-4 hover:text-cobalt"
                    disabled={busy}
                    onClick={() => setEditing(question.id)}
                  >
                    답변 수정
                  </button>
                )}
              </li>
            );
          })}
        </ul>
      )}
      {data && <Pager label="문의 페이지" page={page} totalPages={data.totalPages} onChange={setPage} />}
    </>
  );
}
