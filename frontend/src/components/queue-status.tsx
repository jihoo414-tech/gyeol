/** 한정 발매 순서를 기다리는 동안 보여 줍니다. 기다리지 않으면 자리를 차지하지 않습니다. */
export function QueueStatus({ waiting, onLeave }: { waiting: { ahead: number } | null; onLeave: () => void }) {
  if (!waiting) return null;
  return (
    <div className="mt-3 border border-ink bg-white p-4">
      <p role="status" className="font-semibold">
        내 앞에 {waiting.ahead.toLocaleString("ko-KR")}명이 있습니다
      </p>
      <p className="mt-1 text-sm text-muted">
        차례가 되면 자동으로 이어집니다. 이 화면을 벗어나 2분이 지나면 순서가 사라집니다.
      </p>
      <button
        type="button"
        onClick={onLeave}
        className="mt-1 min-h-11 cursor-pointer text-sm underline underline-offset-4 hover:text-alert"
      >
        줄에서 나가기
      </button>
    </div>
  );
}
