import type { Address } from "@/lib/types";

/** 배송지 입력 칸. 장바구니와 배송지 관리 화면에서 함께 씁니다. */
export function AddressFields({ address }: { address?: Address }) {
  return (
    <>
      <label className="block">
        받는 분
        <input
          name="receiverName"
          required
          maxLength={30}
          autoComplete="name"
          defaultValue={address?.receiverName}
          className="field"
        />
      </label>
      <label className="block">
        연락처
        <input
          name="phone"
          type="tel"
          required
          pattern="0\d{1,2}-?\d{3,4}-?\d{4}"
          title="예: 010-1234-5678"
          placeholder="010-1234-5678"
          autoComplete="tel"
          defaultValue={address?.phone}
          className="field"
        />
      </label>
      <label className="block">
        주소
        <input
          name="address"
          required
          maxLength={200}
          autoComplete="street-address"
          defaultValue={address?.address}
          className="field"
        />
      </label>
    </>
  );
}

export const addressValues = (form: FormData) => ({
  receiverName: form.get("receiverName"),
  phone: form.get("phone"),
  address: form.get("address"),
});
