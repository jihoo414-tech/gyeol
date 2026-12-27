"use client";

import { useState, type FormEvent } from "react";
import { ErrorText } from "@/components/error-text";
import { LoadState, useMemberData } from "@/components/member-data";
import { Pager } from "@/components/pager";
import { useAction } from "@/components/use-action";
import { api } from "@/lib/client-api";
import { koreanDateTime } from "@/lib/format";
import type { BrandPartners, Page } from "@/lib/types";
import { ResultText } from "../result-text";

export function BrandAdmin() {
  const [q, setQ] = useState("");
  const [page, setPage] = useState(0);
  const { data, error, load } = useMemberData<Page<BrandPartners>>(
    `/api/admin/brands?${new URLSearchParams({ q, page: String(page) })}`,
  );
  const { busy, result, run } = useAction();

  function search(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    setQ(String(new FormData(event.currentTarget).get("q")).trim());
    setPage(0);
  }

  function add(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    const form = event.currentTarget;
    const name = String(new FormData(form).get("name")).trim();
    void run(async () => {
      await api("/api/admin/brands", "POST", { name });
      form.reset();
      await load();
    }, `${name} 브랜드를 추가했습니다.`);
  }

  return (
    <>
      <h1 className="font-display text-4xl font-bold">브랜드 관리</h1>
      <p className="mt-3 text-muted">
        초대 링크를 받은 회원은 그 브랜드의 상품, 주문, 반품, 매출을 직접 관리합니다. 담당자가 없는 브랜드는 관리자가
        관리합니다. 수수료율을 바꾸면 그 뒤에 들어온 주문부터 적용됩니다.
      </p>
      <div className="mt-6 grid gap-x-10 gap-y-4 md:grid-cols-2">
        <form onSubmit={search} role="search" className="flex items-end gap-2">
          <label className="flex-1">
            브랜드 찾기
            <input name="q" type="search" maxLength={50} className="field" />
          </label>
          <button className="btn">찾기</button>
        </form>
        <form onSubmit={add} className="flex items-end gap-2">
          <label className="flex-1">
            새 브랜드 이름
            <input name="name" required maxLength={50} className="field" />
          </label>
          <button className="btn" disabled={busy}>
            추가
          </button>
        </form>
      </div>
      <ResultText result={result} />
      {data && <ErrorText>{error}</ErrorText>}
      {!data ? (
        <LoadState error={error} />
      ) : data.items.length === 0 ? (
        <p className="py-10 text-muted">해당하는 브랜드가 없습니다.</p>
      ) : (
        <ul className="mt-2 border-t border-ink">
          {data.items.map((brand) => (
            <BrandRow key={brand.id} brand={brand} reload={load} />
          ))}
        </ul>
      )}
      {data && <Pager label="브랜드 페이지" page={page} totalPages={data.totalPages} onChange={setPage} />}
    </>
  );
}

function BrandRow({ brand, reload }: { brand: BrandPartners; reload: () => Promise<void> }) {
  const { busy, result, run } = useAction();
  /** 서버는 해시만 저장하므로 만든 직후에만 보여 줄 수 있습니다. */
  const [link, setLink] = useState("");

  function invite() {
    if (brand.inviteExpiresAt && !window.confirm("새 링크를 만들면 이전에 만든 링크는 쓸 수 없습니다. 만들까요?")) return;
    void run(async () => {
      const { code } = await api<{ code: string }>(`/api/admin/brands/${brand.id}/invite`, "POST");
      setLink(`${window.location.origin}/partner/join?code=${code}`);
      await reload();
    });
  }

  function changeRate(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    const commissionRate = Number(new FormData(event.currentTarget).get("commissionRate"));
    void run(async () => {
      await api(`/api/admin/brands/${brand.id}/commission-rate`, "PUT", { commissionRate });
      await reload();
    }, `수수료율을 ${commissionRate}%로 저장했습니다. 지금부터 들어오는 주문에 적용됩니다.`);
  }

  return (
    <li className="border-b border-line py-5">
      <div className="flex flex-wrap items-end gap-x-6 gap-y-3">
        <div className="min-w-60 flex-1">
          <p className="font-semibold">{brand.name}</p>
          <p className="text-sm text-muted">
            상품 {brand.productCount.toLocaleString("ko-KR")}개
            {brand.inviteExpiresAt && `, 초대 중 (${koreanDateTime(brand.inviteExpiresAt)}까지)`}
          </p>
          {brand.managers.length === 0 ? (
            <p className="text-sm text-muted">담당자가 없습니다.</p>
          ) : (
            <ul aria-label={`${brand.name} 담당자`}>
              {brand.managers.map((manager) => (
                <li key={manager.memberId} className="flex flex-wrap items-center gap-x-4">
                  <span className="break-all">
                    {manager.name} <span className="text-sm text-muted">({manager.email})</span>
                  </span>
                  <button
                    type="button"
                    disabled={busy}
                    aria-label={`${manager.name} 담당 해제`}
                    onClick={() => {
                      if (!window.confirm(`${manager.name} 님이 더는 ${brand.name} 브랜드를 관리할 수 없게 됩니다.`)) return;
                      void run(async () => {
                        try {
                          await api(`/api/admin/brands/${brand.id}/managers/${manager.memberId}`, "DELETE");
                        } finally {
                          await reload();
                        }
                      }, "담당자를 해제했습니다.");
                    }}
                    className="min-h-11 cursor-pointer text-sm underline underline-offset-4 hover:text-alert"
                  >
                    해제
                  </button>
                </li>
              ))}
            </ul>
          )}
        </div>
        <form onSubmit={changeRate} className="flex items-end gap-2">
          <label className="text-sm">
            수수료율(%)
            <input
              name="commissionRate"
              type="number"
              inputMode="numeric"
              required
              min={0}
              max={100}
              defaultValue={brand.commissionRate}
              aria-label={`${brand.name} 수수료율(%)`}
              className="field w-24"
            />
          </label>
          <button className="btn" disabled={busy} aria-label={`${brand.name} 수수료율 저장`}>
            저장
          </button>
        </form>
        <button type="button" className="btn" disabled={busy} aria-label={`${brand.name} 초대 링크 만들기`} onClick={invite}>
          초대 링크 만들기
        </button>
      </div>
      {link && brand.inviteExpiresAt && (
        <label className="mt-3 block">
          초대 링크
          <input readOnly value={link} onFocus={(event) => event.currentTarget.select()} className="field" />
          <span className="mt-1.5 block text-sm text-muted">
            복사해서 담당자에게 전해 주세요. 한 번만 쓸 수 있고, 이 화면을 떠나면 다시 볼 수 없습니다.
          </span>
        </label>
      )}
      {result?.text && <ResultText result={result} />}
    </li>
  );
}
