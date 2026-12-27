"use client";

import Link from "next/link";
import { Fragment } from "react";
import { useRecentIds } from "@/lib/recent";
import { SUB_CATEGORIES, type Recommendation, type SubCategory } from "@/lib/types";
import { GridPlaceholder, ProductGrid } from "./product-card";
import { useSession } from "./session";
import { useApiData } from "./use-api-data";

/**
 * 홈 화면용. 본 상품, 찜, 구매 기록으로 회원마다 다르게 고릅니다.
 * 로그인하지 않았으면 본 상품만 쓰고, 기록이 없거나 불러오지 못하면 자리를 차지하지 않습니다.
 */
export function RecommendedShelf() {
  const { member, wishedIds } = useSession();
  const recentIds = useRecentIds();
  const ready = member !== undefined && recentIds !== undefined && (member !== null || recentIds.length > 0);
  // 주소가 같아도 로그인하면 추천이 달라지므로 회원이 바뀔 때 다시 불러옵니다.
  const { data, error } = useApiData<Recommendation>(
    ready ? `/api/products/recommended?ids=${recentIds.join(",")}` : null,
    { reloadKey: member?.id },
  );

  if (!ready) return null;
  // 추천이 나올 것이 분명할 때만 자리를 잡아 두어, 새 회원의 화면이 출렁이지 않게 합니다.
  const loading = !data && !error && (recentIds.length > 0 || wishedIds.size > 0);
  if (!loading && !data?.products.length) return null;
  return (
    <section aria-labelledby="recommended-title" className="pt-16">
      <div className="mb-6">
        <h2 id="recommended-title" className="font-display text-2xl font-bold">
          {member ? `${member.name}님을 위한 추천` : "본 상품과 어울리는 추천"}
        </h2>
        {data && <Interests values={data.interests} />}
      </div>
      {data ? <ProductGrid products={data.products} /> : <GridPlaceholder />}
    </section>
  );
}

function Interests({ values }: { values: SubCategory[] }) {
  const interests = SUB_CATEGORIES.filter((sub) => values.includes(sub.value)).sort(
    (a, b) => values.indexOf(a.value) - values.indexOf(b.value),
  );
  return (
    <p className="mt-2 text-sm text-muted">
      관심 있게 보신{" "}
      {interests.map((sub, index) => (
        <Fragment key={sub.value}>
          {index > 0 && ", "}
          <Link
            href={`/products?category=${sub.category}&subCategory=${sub.value}`}
            className="text-ink underline underline-offset-4 hover:text-cobalt"
          >
            {sub.label}
          </Link>
        </Fragment>
      ))}
      {" "}위주로 골랐습니다.
    </p>
  );
}
