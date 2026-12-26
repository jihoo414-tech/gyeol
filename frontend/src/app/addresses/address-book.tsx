"use client";

import { useState, type FormEvent } from "react";
import { AddressFields, addressValues } from "@/components/address-fields";
import { ErrorText } from "@/components/error-text";
import { LoadState, useMemberData } from "@/components/member-data";
import { useAction } from "@/components/use-action";
import { api } from "@/lib/client-api";
import type { Address } from "@/lib/types";

export function AddressBook() {
  const { data: addresses, error: loadError, load } = useMemberData<Address[]>("/api/addresses");
  /** 폼을 연 배송지의 id. 새로 추가할 때는 "new"입니다. */
  const [editing, setEditing] = useState<number | "new" | null>(null);
  const { busy, error, run, clear } = useAction();

  if (!addresses) return <LoadState error={loadError} />;

  const change = (action: () => Promise<unknown>) =>
    run(async () => {
      try {
        await action();
        setEditing(null);
      } finally {
        // 다른 창에서 지운 배송지일 수도 있으니 실패해도 목록을 새로 받습니다.
        await load();
      }
    });

  function open(target: number | "new" | null) {
    clear();
    setEditing(target);
  }

  const alert = <ErrorText>{error || loadError}</ErrorText>;

  const form = (address?: Address) => (
    <form
      onSubmit={(event: FormEvent<HTMLFormElement>) => {
        event.preventDefault();
        const body = addressValues(new FormData(event.currentTarget));
        void change(() =>
          address ? api(`/api/addresses/${address.id}`, "PUT", body) : api("/api/addresses", "POST", body),
        );
      }}
      className="space-y-5 bg-white p-5"
    >
      <h2 className="font-semibold">{address ? "배송지 수정" : "새 배송지"}</h2>
      <AddressFields address={address} />
      {alert}
      <div className="flex items-center gap-4">
        <button className="btn" disabled={busy}>
          저장하기
        </button>
        <button type="button" className="text-btn" disabled={busy} onClick={() => open(null)}>
          취소
        </button>
      </div>
    </form>
  );

  return (
    <div className="mt-8 space-y-6">
      {addresses.length === 0 ? (
        <p className="text-lg">아직 저장한 배송지가 없습니다.</p>
      ) : (
        <ul className="border-t border-ink">
          {addresses.map((address) => (
            <li key={address.id} className="border-b border-line py-5">
              {editing === address.id ? (
                form(address)
              ) : (
                <>
                  <p>
                    <strong className="wrap-anywhere">{address.receiverName}</strong>
                    {address.isDefault && <span className="ml-2 text-sm text-cobalt">기본 배송지</span>}
                  </p>
                  <p className="text-sm text-muted">{address.phone}</p>
                  <p className="mt-1 wrap-anywhere">{address.address}</p>
                  <div className="mt-1 flex flex-wrap gap-x-4">
                    {!address.isDefault && (
                      <button
                        type="button"
                        aria-label={`${address.address} 기본 배송지로 정하기`}
                        className="text-btn hover:text-cobalt"
                        disabled={busy}
                        onClick={() => change(() => api(`/api/addresses/${address.id}/default`, "PUT"))}
                      >
                        기본 배송지로 정하기
                      </button>
                    )}
                    <button
                      type="button"
                      aria-label={`${address.address} 수정`}
                      className="text-btn hover:text-cobalt"
                      disabled={busy}
                      onClick={() => open(address.id)}
                    >
                      수정
                    </button>
                    <button
                      type="button"
                      aria-label={`${address.address} 삭제`}
                      className="text-btn text-muted hover:text-alert"
                      disabled={busy}
                      onClick={() => {
                        if (window.confirm("배송지를 삭제할까요?")) {
                          void change(() => api(`/api/addresses/${address.id}`, "DELETE"));
                        }
                      }}
                    >
                      삭제
                    </button>
                  </div>
                </>
              )}
            </li>
          ))}
        </ul>
      )}
      {editing === null && alert}
      {editing === "new" ? (
        form()
      ) : (
        <button type="button" className="btn" disabled={busy} onClick={() => open("new")}>
          배송지 추가
        </button>
      )}
    </div>
  );
}
