"use client";

import { useManageArea } from "@/components/manage-area";
import { CATEGORIES, SUB_CATEGORIES, type AdminProductDetail } from "@/lib/types";

/** 등록과 수정 화면이 함께 쓰는 입력 칸 */
export function ProductFields({ detail }: { detail?: AdminProductDetail }) {
  const area = useManageArea();
  const product = detail?.product;
  return (
    <div className="grid gap-5 sm:grid-cols-2">
      {/* 담당자의 상품은 서버가 맡은 브랜드로 정합니다. */}
      {area === "/admin" && (
        <label className="block">
          브랜드
          <input name="brand" required maxLength={50} defaultValue={product?.brand} className="field" />
        </label>
      )}
      <label className="block">
        상품 이름
        <input name="name" required maxLength={100} defaultValue={product?.name} className="field" />
      </label>
      <label className="block">
        분류
        <select name="subCategory" required defaultValue={product?.subCategory ?? "TSHIRT"} className="field">
          {CATEGORIES.map((c) => (
            <optgroup key={c.value} label={c.label}>
              {SUB_CATEGORIES.filter((s) => s.category === c.value).map((s) => (
                <option key={s.value} value={s.value}>
                  {s.label}
                </option>
              ))}
            </optgroup>
          ))}
        </select>
      </label>
      <label className="block">
        색상
        <input name="colorHex" type="color" defaultValue={product?.colorHex ?? "#7c8b6f"} className="field p-1.5" />
      </label>
      <label className="block">
        정가(원)
        <input
          name="listPrice"
          type="number"
          required
          min={10}
          max={100000000}
          defaultValue={product?.listPrice}
          className="field"
        />
      </label>
      <label className="block">
        할인율(%)
        <input
          name="discountRate"
          type="number"
          required
          min={0}
          max={90}
          defaultValue={detail?.regularDiscountRate ?? 0}
          className="field"
        />
      </label>
      <label className="block sm:col-span-2">
        설명
        <textarea
          name="description"
          required
          maxLength={1000}
          rows={3}
          defaultValue={detail?.description}
          className="mt-1.5 block w-full border border-line bg-white p-3 text-base"
        />
      </label>
    </div>
  );
}

export function readProduct(form: FormData) {
  return {
    brand: form.get("brand"),
    name: form.get("name"),
    subCategory: form.get("subCategory"),
    colorHex: form.get("colorHex"),
    description: form.get("description"),
    listPrice: Number(form.get("listPrice")),
    discountRate: Number(form.get("discountRate")),
  };
}
