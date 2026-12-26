"use client";

import { useState } from "react";
import { LoadState, useMemberData } from "@/components/member-data";
import { Pager } from "@/components/pager";
import { QuestionContent } from "@/components/question-content";
import { QuestionProduct } from "@/components/question-product";
import type { Page, ProductQuestion } from "@/lib/types";

export function QuestionList() {
  const [page, setPage] = useState(0);
  const { data, error } = useMemberData<Page<ProductQuestion>>(`/api/questions/mine?page=${page}`);

  if (!data) return <LoadState error={error} />;
  if (data.totalItems === 0) {
    return <p className="mt-8 text-lg">아직 남긴 문의가 없습니다. 상품 상세에서 문의할 수 있습니다.</p>;
  }
  return (
    <>
      {error && (
        <p role="alert" className="mt-4 text-alert">
          {error}
        </p>
      )}
      <ul className="mt-8 border-t border-ink">
        {data.items.map((item) => (
          <li key={item.question.id} className="border-b border-line py-5">
            <QuestionProduct item={item} />
            <QuestionContent question={item.question} />
          </li>
        ))}
      </ul>
      <Pager label="내 문의 페이지" page={page} totalPages={data.totalPages} onChange={setPage} />
    </>
  );
}
