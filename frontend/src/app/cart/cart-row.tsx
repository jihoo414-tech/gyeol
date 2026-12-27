import Link from "next/link";
import { GarmentTile } from "@/components/garment";
import { TimeSaleLabel } from "@/components/time-sale";
import { koreanDateTime, won } from "@/lib/format";
import type { CartLine } from "@/lib/types";

/** 장바구니 상품 한 줄. included는 이번 주문에 넣는지입니다. */
export function CartRow({
  line,
  included,
  busy,
  onSaleEnd,
  onToggle,
  onQuantity,
  onDelete,
}: {
  line: CartLine;
  included: boolean;
  busy: boolean;
  /** 타임세일이 끝나 가격을 다시 받아야 할 때 부릅니다. */
  onSaleEnd: () => void;
  onToggle: () => void;
  onQuantity: (quantity: number) => void;
  onDelete: () => void;
}) {
  return (
    <li className="flex gap-4 border-b border-line py-5">
      <input
        type="checkbox"
        checked={included}
        onChange={onToggle}
        aria-label={`${line.name} 주문에 포함`}
        className="mt-1 size-5 shrink-0 accent-cobalt"
      />
      <GarmentTile product={{ ...line, id: line.productId }} sizes="96px" className="h-28 w-24 shrink-0" />
      <div className="min-w-0 flex-1">
        <p className="text-sm text-muted">{line.brand}</p>
        {line.onSale ? (
          <Link href={`/products/${line.productId}`} className="underline-offset-4 hover:underline">
            {line.name}
          </Link>
        ) : (
          <p>{line.name}</p>
        )}
        <p className="text-sm text-muted">사이즈 {line.size}</p>
        <div className="mt-3 flex flex-wrap items-center gap-x-4 gap-y-2">
          <div className="flex items-center border border-line bg-white">
            <button
              type="button"
              aria-label={`${line.name} 수량 줄이기`}
              className="size-10 cursor-pointer disabled:cursor-not-allowed disabled:text-line"
              disabled={busy || line.quantity <= 1}
              onClick={() => onQuantity(line.quantity - 1)}
            >
              −
            </button>
            <span className="w-8 text-center tabular-nums">{line.quantity}</span>
            <button
              type="button"
              aria-label={`${line.name} 수량 늘리기`}
              className="size-10 cursor-pointer disabled:cursor-not-allowed disabled:text-line"
              disabled={busy || line.quantity >= Math.min(line.stock, line.release?.limitPerMember ?? 99)}
              onClick={() => onQuantity(line.quantity + 1)}
            >
              +
            </button>
          </div>
          <button
            type="button"
            aria-label={`${line.name} 삭제`}
            className="min-h-10 cursor-pointer text-sm text-muted underline underline-offset-4 hover:text-alert"
            disabled={busy}
            onClick={onDelete}
          >
            삭제
          </button>
          <p className="ml-auto font-semibold">{won(line.unitPrice * line.quantity)}</p>
        </div>
        {line.timeSale && <TimeSaleLabel endsAt={line.timeSale.endsAt} onEnd={onSaleEnd} className="mt-2" />}
        {line.release && (
          <p className="mt-2 text-sm text-cobalt">
            {!line.release.opened && `${koreanDateTime(line.release.opensAt)} 발매, `}한 사람당{" "}
            {line.release.limitPerMember}개까지
          </p>
        )}
        {line.quantity > line.stock && (
          <p className="mt-2 text-sm text-alert">
            {!line.onSale
              ? "판매가 중지된 상품입니다."
              : line.stock === 0
                ? "품절된 상품입니다."
                : `재고가 ${line.stock}개만 남았습니다.`}
          </p>
        )}
      </div>
    </li>
  );
}
