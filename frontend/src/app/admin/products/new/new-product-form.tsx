"use client";

import { useRouter } from "next/navigation";
import { useState, type FormEvent } from "react";
import { useManageArea } from "@/components/manage-area";
import { useAction } from "@/components/use-action";
import { api } from "@/lib/client-api";
import { ResultText } from "../../result-text";
import { ProductFields, readProduct } from "../product-fields";
import { ReleaseFields, readRelease } from "../release-fields";

export function NewProductForm() {
  const area = useManageArea();
  const router = useRouter();
  const { busy, result, run } = useAction();
  const [rows, setRows] = useState([0]);
  const [limited, setLimited] = useState(false);

  function submit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    const form = event.currentTarget;
    const data = new FormData(form);
    const stocks = data.getAll("stock");
    const options = data.getAll("size").map((size, i) => ({ size, stock: Number(stocks[i]) }));
    void run(async () => {
      const { id } = await api<{ id: number }>(`/api${area}/products`, "POST", {
        product: readProduct(data),
        options,
        release: limited ? readRelease(data) : null,
      });
      form.reset();
      setRows([0]);
      setLimited(false);
      router.push(`${area}/products/${id}`);
    });
  }

  return (
    <form onSubmit={submit} className="max-w-2xl space-y-8">
      <h1 className="font-display text-4xl font-bold">상품 등록</h1>
      <ProductFields />
      <fieldset>
        <legend className="font-semibold">사이즈와 재고</legend>
        {rows.map((row, index) => (
          <div key={row} className="mt-3 flex items-end gap-3">
            <label className="flex-1">
              사이즈
              <input name="size" required maxLength={20} className="field" />
            </label>
            <label className="flex-1">
              재고
              <input name="stock" type="number" required min={0} max={100000} className="field" />
            </label>
            <button
              type="button"
              aria-label={`${index + 1}번째 사이즈 빼기`}
              disabled={rows.length === 1}
              onClick={() => setRows(rows.filter((r) => r !== row))}
              className="min-h-12 cursor-pointer px-2 text-sm underline underline-offset-4 disabled:cursor-not-allowed disabled:text-line"
            >
              빼기
            </button>
          </div>
        ))}
        <button
          type="button"
          disabled={rows.length >= 30}
          onClick={() => setRows([...rows, Math.max(...rows) + 1])}
          className="mt-3 min-h-11 cursor-pointer text-cobalt underline underline-offset-4"
        >
          사이즈 추가
        </button>
      </fieldset>
      <fieldset>
        <legend className="font-semibold">판매 방식</legend>
        <label className="mt-2 flex min-h-11 cursor-pointer items-center gap-3">
          <input
            type="checkbox"
            checked={limited}
            onChange={(event) => setLimited(event.target.checked)}
            className="size-5 accent-cobalt"
          />
          한정 발매로 등록
        </label>
        {limited && <ReleaseFields />}
      </fieldset>
      <div>
        <p className="mb-4 text-sm text-muted">
          사진은 등록한 다음 화면에서 올릴 수 있습니다.
          {area === "/partner" && " 관리자가 승인하면 판매를 시작합니다."}
        </p>
        <button className="btn" disabled={busy}>
          등록하기
        </button>
        <ResultText result={result} />
      </div>
    </form>
  );
}
