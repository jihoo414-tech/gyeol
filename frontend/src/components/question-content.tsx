import { koreanDateTime } from "@/lib/format";
import type { Question } from "@/lib/types";

/** 문의 하나의 상태, 내용, 답변. 상품 상세, 내 문의, 관리 화면이 함께 씁니다. */
export function QuestionContent({ question }: { question: Question }) {
  return (
    <>
      <p className="flex flex-wrap items-center gap-x-3 text-sm text-muted">
        <span className={question.answered ? "font-semibold text-cobalt" : ""}>
          {question.answered ? "답변 완료" : "답변 대기"}
        </span>
        {question.secret && question.content !== null && <span>비밀글</span>}
        <span>{question.author}</span>
        <time dateTime={question.createdAt}>{koreanDateTime(question.createdAt)}</time>
      </p>
      {question.content === null ? (
        <p className="mt-2 text-muted">비밀글입니다.</p>
      ) : (
        <p className="mt-2 max-w-prose leading-relaxed wrap-anywhere whitespace-pre-line">{question.content}</p>
      )}
      {question.answer !== null && question.answeredAt !== null && (
        <div className="mt-3 max-w-prose border-l-2 border-cobalt pl-4">
          <p className="flex flex-wrap items-center gap-x-3 text-sm text-muted">
            <strong className="text-ink">판매자 답변</strong>
            <time dateTime={question.answeredAt}>{koreanDateTime(question.answeredAt)}</time>
          </p>
          <p className="mt-1 leading-relaxed wrap-anywhere whitespace-pre-line">{question.answer}</p>
        </div>
      )}
    </>
  );
}
