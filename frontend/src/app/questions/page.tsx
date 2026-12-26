import type { Metadata } from "next";
import { QuestionList } from "./question-list";

export const metadata: Metadata = { title: "내 문의" };

export default function QuestionsPage() {
  return (
    <div className="mx-auto max-w-3xl px-4 pt-12">
      <h1 className="font-display text-4xl font-bold">내 문의</h1>
      <QuestionList />
    </div>
  );
}
