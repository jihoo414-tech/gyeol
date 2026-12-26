import type { Metadata } from "next";
import { GradeView } from "./grade-view";

export const metadata: Metadata = { title: "회원 등급" };

export default function GradePage() {
  return (
    <div className="mx-auto max-w-3xl px-4 pt-12">
      <h1 className="font-display text-4xl font-bold">회원 등급</h1>
      <GradeView />
    </div>
  );
}
