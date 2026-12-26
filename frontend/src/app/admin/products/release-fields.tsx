import { fromKoreanInput, toKoreanInput } from "@/lib/format";
import type { Release } from "@/lib/types";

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
          defaultValue={release ? toKoreanInput(release.opensAt) : undefined}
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
    opensAt: fromKoreanInput(form.get("opensAt")),
    limitPerMember: Number(form.get("limitPerMember")),
  };
}
