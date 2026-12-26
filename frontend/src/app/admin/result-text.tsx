export function ResultText({ result }: { result: { ok: boolean; text: string } | null }) {
  return (
    <p role="status" className={`min-h-6 ${result?.ok === false ? "text-alert" : ""}`}>
      {result?.text}
    </p>
  );
}
