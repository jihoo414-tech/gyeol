"use client";

import { useRouter } from "next/navigation";
import { useState } from "react";
import { errorMessage, loginHref, needsLogin } from "@/lib/client-api";
import type { Product } from "@/lib/types";
import { ErrorText } from "./error-text";
import { useSession } from "./session";

export function WishButton({ product, className = "" }: { product: Product; className?: string }) {
  const router = useRouter();
  const { wishedIds, setWished } = useSession();
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState("");
  const wished = wishedIds.has(product.id);

  async function toggle() {
    setBusy(true);
    setError("");
    try {
      await setWished(product.id, !wished);
    } catch (e) {
      if (needsLogin(e)) router.push(loginHref());
      else setError(errorMessage(e));
    } finally {
      setBusy(false);
    }
  }

  return (
    <div className={`flex flex-col items-end ${className}`}>
      <button
        type="button"
        aria-pressed={wished}
        aria-label={`${product.name} 찜하기`}
        disabled={busy}
        onClick={toggle}
        className="grid size-11 cursor-pointer place-items-center hover:text-cobalt aria-pressed:text-cobalt"
      >
        <svg viewBox="0 0 24 24" aria-hidden="true" className="size-6">
          <path
            d="M12 20.5 4.2 12.7a5 5 0 0 1 7.1-7.1l.7.7.7-.7a5 5 0 0 1 7.1 7.1Z"
            fill={wished ? "currentColor" : "none"}
            stroke="currentColor"
            strokeWidth="1.6"
            strokeLinejoin="round"
          />
        </svg>
      </button>
      <ErrorText className="bg-white px-2 py-1 text-sm">{error}</ErrorText>
    </div>
  );
}
