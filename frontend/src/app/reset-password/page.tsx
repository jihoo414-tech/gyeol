import type { Metadata } from "next";
import { ResetPasswordForm } from "./reset-password-form";

export const metadata: Metadata = { title: "새 비밀번호 정하기" };

export default function Page() {
  return (
    <div className="mx-auto max-w-sm px-4 pt-16">
      <h1 className="font-display text-4xl font-bold">새 비밀번호 정하기</h1>
      <ResetPasswordForm />
    </div>
  );
}
