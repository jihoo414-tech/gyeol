import Link from "next/link";
import type { Address } from "@/lib/types";

const addressOption =
  "flex cursor-pointer items-start gap-3 border border-line bg-white p-3 has-checked:border-ink has-focus-visible:outline-2 has-focus-visible:outline-cobalt";

/** 저장한 배송지 고르기. selected가 없으면 새 배송지를 입력합니다. */
export function AddressPicker({
  addresses,
  selected,
  onSelect,
}: {
  addresses: Address[];
  selected?: Address;
  onSelect: (id: number | "new") => void;
}) {
  return (
    <fieldset>
      <legend className="sr-only">배송지 선택</legend>
      <div className="max-h-96 space-y-2 overflow-y-auto">
        {addresses.map((a) => (
          <label key={a.id} className={addressOption}>
            <input
              type="radio"
              name="addressId"
              checked={selected?.id === a.id}
              onChange={() => onSelect(a.id)}
              className="mt-1 size-4 shrink-0 accent-cobalt"
            />
            <span className="min-w-0 wrap-anywhere">
              <span className="font-semibold">{a.receiverName}</span>
              {a.isDefault && <span className="ml-2 text-sm text-cobalt">기본 배송지</span>}
              <span className="block text-sm text-muted">{a.phone}</span>
              <span className="block text-sm">{a.address}</span>
            </span>
          </label>
        ))}
        <label className={addressOption}>
          <input
            type="radio"
            name="addressId"
            checked={!selected}
            onChange={() => onSelect("new")}
            className="mt-1 size-4 shrink-0 accent-cobalt"
          />
          새 배송지 입력
        </label>
      </div>
      <Link
        href="/addresses"
        className="inline-flex min-h-11 items-center text-sm underline underline-offset-4 hover:text-cobalt"
      >
        배송지 관리
      </Link>
    </fieldset>
  );
}
