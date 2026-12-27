"use client";

import Link from "next/link";
import type { FormEvent } from "react";
import { useManageArea } from "@/components/manage-area";
import { LoadState, useMemberData } from "@/components/member-data";
import { useAction } from "@/components/use-action";
import { api } from "@/lib/client-api";
import type { AdminProductDetail, ProductOption } from "@/lib/types";
import { ResultText } from "../../result-text";
import { ProductFields, readProduct } from "../product-fields";
import { ApprovalPanel } from "./approval-panel";
import { Photos } from "./photos";
import { ReleaseEditor } from "./release-editor";
import { TimeSaleEditor } from "./time-sale-editor";

export function ProductEditor({ id }: { id: string }) {
  const area = useManageArea();
  const url = `/api${area}/products/${id}`;
  const { data: detail, error, load } = useMemberData<AdminProductDetail>(url);
  const info = useAction();
  const sale = useAction();
  const option = useAction();
  if (!detail) return <LoadState error={error} />;
  const { product, onSale, approval, rejectReason, options, imageIds, timeSale } = detail;

  function save(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    const body = readProduct(new FormData(event.currentTarget));
    void info.run(async () => {
      await api(url, "PUT", body);
      await load();
    }, "저장했습니다.");
  }

  function addOption(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    const form = event.currentTarget;
    const data = new FormData(form);
    void option.run(async () => {
      await api(`${url}/options`, "POST", { size: data.get("size"), stock: Number(data.get("stock")) });
      form.reset();
      await load();
    }, "사이즈를 추가했습니다.");
  }

  return (
    <>
      <h1 className="font-display text-4xl font-bold">{product.name}</h1>
      {approval !== "APPROVED" ? (
        <ApprovalPanel url={url} approval={approval} rejectReason={rejectReason} onChange={load} />
      ) : (
        <div className="mt-4 flex flex-wrap items-center gap-x-6 gap-y-2">
          <p className={onSale ? "" : "text-alert"}>{onSale ? "판매 중" : "판매 중지"}</p>
          <button
            type="button"
            disabled={sale.busy}
            onClick={() =>
              sale.run(async () => {
                await api(`${url}/on-sale`, "PUT", { onSale: !onSale });
                await load();
              })
            }
            className="min-h-11 cursor-pointer underline underline-offset-4 hover:text-cobalt"
          >
            {onSale ? "판매 중지하기" : "다시 판매하기"}
          </button>
          {onSale && (
            <Link href={`/products/${id}`} className="py-2 underline underline-offset-4 hover:text-cobalt">
              상점에서 보기
            </Link>
          )}
          <ResultText result={sale.result} />
        </div>
      )}

      <Photos productUrl={url} imageIds={imageIds} onChange={load} />

      <section className="mt-10 max-w-2xl">
        <h2 className="font-display text-2xl font-bold">재고</h2>
        <ul className="mt-4 border-t border-ink">
          {options.map((o) => (
            <StockRow key={o.id} option={o} onChange={load} />
          ))}
        </ul>
        <form onSubmit={addOption} className="mt-4 flex items-end gap-3">
          <label className="flex-1">
            새 사이즈
            <input name="size" required maxLength={20} className="field" />
          </label>
          <label className="flex-1">
            처음 재고
            <input name="stock" type="number" required min={0} max={100000} className="field" />
          </label>
          <button className="btn shrink-0" disabled={option.busy}>
            추가
          </button>
        </form>
        <ResultText result={option.result} />
      </section>

      <TimeSaleEditor url={`${url}/time-sale`} timeSale={timeSale} onChange={load} />

      <ReleaseEditor url={`${url}/release`} release={product.release} onChange={load} />

      <section className="mt-10 max-w-2xl">
        <h2 className="mb-4 font-display text-2xl font-bold">상품 정보</h2>
        <form onSubmit={save}>
          <ProductFields detail={detail} />
          <button className="btn mt-6" disabled={info.busy}>
            저장하기
          </button>
          <ResultText result={info.result} />
        </form>
      </section>
    </>
  );
}

function StockRow({ option, onChange }: { option: ProductOption; onChange: () => Promise<void> }) {
  const area = useManageArea();
  const { busy, result, run } = useAction();

  function adjust(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    const form = event.currentTarget;
    const change = Number(new FormData(form).get("change"));
    void run(async () => {
      await api(`/api${area}/options/${option.id}/stock`, "POST", { change });
      form.reset();
      await onChange();
    });
  }

  return (
    <li className="border-b border-line py-3">
      <form onSubmit={adjust} className="flex items-center gap-4">
        <p className="min-w-0 flex-1">
          {option.size}{" "}
          <span className={`tabular-nums ${option.stock === 0 ? "text-alert" : "text-muted"}`}>{option.stock}개</span>
        </p>
        <input
          name="change"
          type="number"
          required
          min={-option.stock}
          max={100000}
          placeholder="+5, -3"
          aria-label={`${option.size} 재고 증감`}
          className="h-11 w-28 border border-line bg-white px-3"
        />
        <button className="btn min-h-11 shrink-0 px-4" disabled={busy} aria-label={`${option.size} 재고 반영`}>
          반영
        </button>
      </form>
      {result?.ok === false && <ResultText result={result} />}
    </li>
  );
}
