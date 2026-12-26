/** 여럿 중 하나를 골라 목록을 바꾸는 버튼 묶음. 주소는 바뀌지 않습니다. */
export function FilterButtons<T extends string>({
  label,
  items,
  value,
  onChange,
}: {
  label: string;
  items: readonly { value: T; label: string }[];
  value: T;
  onChange: (value: T) => void;
}) {
  return (
    <div role="group" aria-label={label} className="mt-6 flex flex-wrap gap-x-5 text-sm">
      {items.map((item) => (
        <button
          key={item.value}
          type="button"
          aria-pressed={item.value === value}
          onClick={() => onChange(item.value)}
          className="min-h-11 cursor-pointer text-muted hover:text-cobalt aria-pressed:font-semibold aria-pressed:text-ink"
        >
          {item.label}
        </button>
      ))}
    </div>
  );
}
