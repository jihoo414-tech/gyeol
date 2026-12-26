"use client";

import type { FormEvent } from "react";
import { useAction } from "@/components/use-action";
import { api } from "@/lib/client-api";
import type { Release } from "@/lib/types";
import { ResultText } from "../../result-text";
import { ReleaseFields, readRelease } from "../release-fields";

type Props = { url: string; release: Release | null; onChange: () => Promise<void> };

export function ReleaseEditor({ url, release, onChange }: Props) {
  const { busy, result, run } = useAction();

  function save(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    const body = readRelease(new FormData(event.currentTarget));
    void run(async () => {
      await api(url, "PUT", body);
      await onChange();
    }, "한정 발매를 저장했습니다.");
  }

  return (
    <section className="mt-10 max-w-2xl">
      <h2 className="font-display text-2xl font-bold">한정 발매</h2>
      <p className="mt-2 text-sm text-muted">
        발매 시각부터 판매하고, 그때부터 한 회원이 산 수량을 사이즈를 합쳐 제한합니다. 발매 시각을 바꾸면 새 시각부터 다시
        셉니다.
      </p>
      {/* 저장하거나 해제하면 입력 칸을 새 값으로 다시 그립니다. */}
      <form key={release ? `${release.opensAt}/${release.limitPerMember}` : "none"} onSubmit={save}>
        <ReleaseFields release={release} />
        <div className="mt-6 flex items-center gap-6">
          <button className="btn" disabled={busy}>
            {release ? "발매 조건 바꾸기" : "한정 발매로 바꾸기"}
          </button>
          {release && (
            <button
              type="button"
              disabled={busy}
              onClick={() => {
                if (!window.confirm("발매 시각과 구매 수량 제한을 없애고 바로 판매합니다.")) return;
                void run(async () => {
                  await api(url, "DELETE");
                  await onChange();
                }, "일반 상품으로 바꿨습니다.");
              }}
              className="min-h-11 cursor-pointer underline underline-offset-4 hover:text-alert"
            >
              한정 발매 해제
            </button>
          )}
        </div>
      </form>
      <ResultText result={result} />
    </section>
  );
}
