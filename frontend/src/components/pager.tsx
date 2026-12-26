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
