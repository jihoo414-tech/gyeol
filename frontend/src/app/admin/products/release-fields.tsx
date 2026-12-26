import type { Release } from "@/lib/types";

const KST_OFFSET = 9 * 60 * 60 * 1000;

/** 화면의 다른 날짜와 같이 한국 시간으로 보여 주고 받습니다. */
const toInput = (iso: string) => new Date(Date.parse(iso) + KST_OFFSET).toISOString().slice(0, 16);

/** 등록과 수정 화면이 함께 쓰는 한정 발매 입력 칸 */
export function ReleaseFields({ release }: { release?: Release | null }) {
  return (
    <div className="mt-3 grid gap-5 sm:grid-cols-2">
      <label className="block">
        발매 시각(한국 시간)
        <input
          name="opensAt"
          type="datetime-local"
          required
          max="9999-12-31T00:00"
          defaultValue={release ? toInput(release.opensAt) : undefined}
          className="field"
        />
      </label>
      <label className="block">
        1인당 구매 수량(개)
        <input
          name="limitPerMember"
          type="number"
          required
          min={1}
          max={99}
          defaultValue={release?.limitPerMember ?? 1}
          className="field"
        />
      </label>
    </div>
  );
}

export function readRelease(form: FormData) {
  return {
    opensAt: new Date(`${form.get("opensAt")}:00+09:00`).toISOString(),
    limitPerMember: Number(form.get("limitPerMember")),
  };
}
