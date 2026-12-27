import { toKoreanInput } from "@/lib/format";

/** 한국 시간으로 이번 달(YYYY-MM) */
export const thisMonth = () => toKoreanInput(new Date().toISOString()).slice(0, 7);

function addMonth(month: string, change: number) {
  const [year, number] = month.split("-").map(Number);
  return new Date(Date.UTC(year, number - 1 + change)).toISOString().slice(0, 7);
}

export function monthLabel(month: string) {
  const [year, number] = month.split("-").map(Number);
  return `${year}년 ${number}월`;
}

export function MonthPicker({ month, onChange }: { month: string; onChange: (month: string) => void }) {
  const button = "min-h-11 cursor-pointer px-3 hover:text-cobalt disabled:cursor-not-allowed disabled:text-line";
  return (
    <div role="group" aria-label="정산할 달" className="mt-6 -ml-3 flex items-center gap-2">
      <button type="button" className={button} onClick={() => onChange(addMonth(month, -1))}>
        이전 달
      </button>
      <span aria-live="polite" className="font-semibold tabular-nums">
        {monthLabel(month)}
      </span>
      <button
        type="button"
        className={button}
        disabled={month >= thisMonth()}
        onClick={() => onChange(addMonth(month, 1))}
      >
        다음 달
      </button>
    </div>
  );
}
