const KST_OFFSET = 9 * 60 * 60 * 1000;

export const won = (value: number) => `${value.toLocaleString("ko-KR")}원`;

/** 빼는 금액을 표시합니다. 0원에는 빼기 기호를 붙이지 않습니다. */
export const minusWon = (value: number) => won(value === 0 ? 0 : -value);

/** 예: 2026년 1월 2일 오후 3:04. 보는 곳과 상관없이 한국 시간입니다. */
export const koreanDateTime = (iso: string) =>
  new Date(iso).toLocaleString("ko-KR", {
    timeZone: "Asia/Seoul",
    dateStyle: "long",
    timeStyle: "short",
  });

/** 예: 오후 3:04. 한국 시간입니다. */
export const koreanTime = (iso: string) =>
  new Date(iso).toLocaleTimeString("ko-KR", { timeZone: "Asia/Seoul", timeStyle: "short" });

/** datetime-local 입력 칸에 넣을 한국 시간 */
export const toKoreanInput = (iso: string) => new Date(Date.parse(iso) + KST_OFFSET).toISOString().slice(0, 16);

/** datetime-local 입력 칸에 적은 한국 시간을 서버가 받는 시각으로 바꿉니다. */
export const fromKoreanInput = (value: FormDataEntryValue | null) => new Date(`${value}:00+09:00`).toISOString();
