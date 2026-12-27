import type { Metadata } from "next";
import { ForgotPasswordForm } from "./forgot-password-form";

export const metadata: Metadata = { title: "비밀번호 찾기" };

export default function Page() {
  return (
    <div className="mx-auto max-w-sm px-4 pt-16">
      <h1 className="font-display text-4xl font-bold">비밀번호 찾기</h1>
      <ForgotPasswordForm />
    </div>
  );
}
