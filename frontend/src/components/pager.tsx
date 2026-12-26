import { useEffect } from "react";

export function Pager({
  label,
  page,
  totalPages,
  onChange,
}: {
  label: string;
  page: number;
  totalPages: number;
  onChange: (page: number) => void;
}) {
  // 마지막 페이지의 항목을 모두 처리해 그 페이지가 없어지면 남은 페이지로 옮깁니다.
  const lastPage = Math.max(totalPages - 1, 0);
  useEffect(() => {
    if (page > lastPage) onChange(lastPage);
  }, [page, lastPage, onChange]);

  if (totalPages <= 1) return null;
  const button = "min-h-11 cursor-pointer px-3 hover:text-cobalt disabled:cursor-not-allowed disabled:text-line";
  return (
    <nav aria-label={label} className="mt-6 flex items-center justify-center gap-4">
      <button type="button" className={button} disabled={page === 0} onClick={() => onChange(page - 1)}>
        이전
      </button>
      <span className="tabular-nums">
        {page + 1} / {totalPages}
      </span>
      <button type="button" className={button} disabled={page + 1 >= totalPages} onClick={() => onChange(page + 1)}>
        다음
      </button>
    </nav>
  );
}
