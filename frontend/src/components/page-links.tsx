import Link from "next/link";

/** 처음, 마지막, 현재 페이지와 그 양옆만 고릅니다. 한 페이지만 빠질 자리는 줄이지 않고 채웁니다. */
function shownPages(page: number, totalPages: number) {
  const last = totalPages - 1;
  return Array.from({ length: totalPages }, (_, i) => i).filter(
    (i) =>
      i === 0 || i === last || Math.abs(i - page) <= 1 || (i === 1 && page === 3) || (i === last - 1 && page === last - 3),
  );
}

/** 주소로 옮겨 다니는 페이지 번호. page는 0부터 셉니다. */
export function PageLinks({
  page,
  totalPages,
  href,
}: {
  page: number;
  totalPages: number;
  href: (page: number) => string;
}) {
  if (totalPages <= 1) return null;
  const pages = shownPages(page, totalPages);
  return (
    <nav aria-label="페이지" className="mt-14 flex flex-wrap justify-center gap-1 md:gap-2">
      {pages.map((i, index) => (
        <span key={i} className="contents">
          {index > 0 && i - pages[index - 1] > 1 && (
            <span aria-hidden className="grid h-11 w-5 place-items-center text-muted">
              …
            </span>
          )}
          <Link
            href={href(i)}
            aria-label={`${i + 1}페이지`}
            aria-current={i === page ? "page" : undefined}
            className="grid h-11 min-w-11 place-items-center px-1 hover:text-cobalt aria-[current]:bg-ink aria-[current]:text-white"
          >
            {i + 1}
          </Link>
        </span>
      ))}
    </nav>
  );
}
