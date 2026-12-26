import type { ReactNode } from "react";

/** 실패 안내. 글이 없으면 자리를 차지하지 않습니다. */
export function ErrorText({ children, className = "" }: { children?: ReactNode; className?: string }) {
  if (!children) return null;
  return (
    <p role="alert" className={`text-alert ${className}`}>
      {children}
    </p>
  );
}
