"use client";

import Link from "next/link";
import { useState } from "react";
import { ErrorText } from "@/components/error-text";
import { LoadState, useMemberData } from "@/components/member-data";
import { Pager } from "@/components/pager";
import { koreanDateTime, won } from "@/lib/format";
import { POINT_TYPE, type PointHistory, type Points } from "@/lib/types";

const link = "underline underline-offset-4 hover:text-cobalt";

function Source({ item }: { item: PointHistory }) {
  if (item.orderId) {
    return (
      <Link href={`/orders/${item.orderId}`} className={link}>
        주문 {item.orderId}
      </Link>
    );
  }
  if (!item.productOnSale) return "판매를 멈춘 상품";
  return (
    <Link href={`/products/${item.productId}#reviews`} className={link}>
      상품 보기
    </Link>
  );
}

export function PointList() {
  const [page, setPage] = useState(0);
  const { data, error } = useMemberData<Points>(`/api/points?page=${page}`);
  if (!data) return <LoadState error={error} />;
  return (
    <>
      <p className="mt-6">
        쓸 수 있는 적립금{" "}
        <strong className="block text-3xl tabular-nums">{won(Math.max(data.balance, 0))}</strong>
      </p>
      {data.balance < 0 && (
        <p className="mt-2 text-alert">
          이미 쓴 적립금이 반품으로 취소되어 {won(-data.balance)}이 모자랍니다. 다음에 쌓이는 적립금에서 먼저 채웁니다.
        </p>
      )}
      <p className="mt-4 text-sm text-muted">
        배송이 끝나면 결제 금액의 {data.rewardPercent}%가, 배송받은 상품에 리뷰를 쓰면 상품마다 한 번{" "}
        {won(data.reviewReward)}이 쌓입니다. 구매 적립률은{" "}
        <Link href="/grade" className={link}>
          회원 등급
        </Link>
        에 따라 달라집니다.
      </p>
      <ErrorText className="mt-4">{error}</ErrorText>
      {data.history.totalItems === 0 ? (
        <p className="py-10 text-muted">아직 적립금 내역이 없습니다.</p>
      ) : (
        <ul aria-label="적립금 내역" className="mt-8 border-t border-ink">
          {data.history.items.map((item) => (
            <li key={item.id} className="flex items-center justify-between gap-6 border-b border-line py-4">
              <div>
                <p>{POINT_TYPE[item.type]}</p>
                <p className="text-sm text-muted">
                  {koreanDateTime(item.createdAt)}, <Source item={item} />
                </p>
              </div>
              <strong className={`shrink-0 tabular-nums ${item.amount > 0 ? "text-cobalt" : ""}`}>
                {item.amount > 0 ? "+" : "−"}
                {won(Math.abs(item.amount))}
              </strong>
            </li>
          ))}
        </ul>
      )}
      <Pager label="적립금 내역 페이지" page={page} totalPages={data.history.totalPages} onChange={setPage} />
    </>
  );
}
