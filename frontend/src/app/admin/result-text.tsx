import type { ActionResult } from "@/components/use-action";

export function ResultText({ result }: { result: ActionResult | null }) {
  return (
    <p role="status" className={`min-h-6 ${result?.ok === false ? "text-alert" : ""}`}>
      {result?.text}
    </p>
  );
}
