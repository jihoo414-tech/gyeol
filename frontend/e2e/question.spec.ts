import { randomUUID } from "node:crypto";
import { expect, test } from "@playwright/test";
import { openProduct, signUp } from "./helpers";

const PRODUCT = "라운드 토 더비";

test("비밀글로 문의하고 관리자가 답하면 쓴 사람만 답변을 본다", async ({ page, browser }) => {
  const content = `발볼이 넓은데 괜찮을까요? ${randomUUID().slice(0, 8)}`;
  await signUp(page);
  await openProduct(page, PRODUCT);
  const questions = page.getByRole("region", { name: /^상품 문의/ });
  await questions.getByRole("button", { name: "문의하기" }).click();
  await questions.getByLabel("문의 내용").fill(content);
  await questions.getByLabel(/비밀글로 쓰기/).check();
  await questions.getByRole("button", { name: "등록하기" }).click();
  await expect(questions.getByRole("listitem").filter({ hasText: content })).toContainText("답변 대기");

  const admin = await browser.newPage();
  await admin.goto("/login?next=/admin/questions");
  await admin.getByLabel("이메일").fill("admin@example.com");
  await admin.getByLabel("비밀번호").fill("admin-pass-1");
  await admin.getByRole("main").getByRole("button", { name: "로그인" }).click();
  await expect(admin.getByRole("heading", { name: "문의 관리" })).toBeVisible();
  // 대기 목록은 오래된 것부터라 쌓인 문의가 많으면 뒤 페이지에 있습니다. 최신순인 전체에서 찾습니다.
  await admin.getByRole("button", { name: "전체" }).click();
  const row = admin.getByRole("main").getByRole("listitem").filter({ hasText: content });
  await row.getByLabel("답변").fill("반 치수 크게 고르세요.");
  await row.getByRole("button", { name: "답변 등록하기" }).click();
  await expect(row).toContainText("답변 완료");
  await row.getByRole("button", { name: "답변 수정" }).click();
  await row.getByLabel("답변").fill("한 치수 크게 고르세요.");
  await row.getByRole("button", { name: "답변 수정하기" }).click();
  await expect(row).toContainText("한 치수 크게 고르세요.");
  await admin.close();

  await questions.getByRole("link", { name: "내 문의 보기" }).click();
  await expect(page.getByRole("heading", { level: 1, name: "내 문의" })).toBeVisible();
  const mine = page.getByRole("main").getByRole("listitem").filter({ hasText: content, visible: true });
  await expect(mine).toContainText(PRODUCT);
  await expect(mine).toContainText("한 치수 크게 고르세요.");

  const visitor = await browser.newPage();
  await openProduct(visitor, PRODUCT);
  const list = visitor.getByRole("region", { name: /^상품 문의/ });
  await expect(list.getByRole("listitem").filter({ hasText: "비밀글입니다." }).first()).toContainText("김**");
  await expect(list).not.toContainText(content);
  await expect(list).not.toContainText("한 치수 크게 고르세요.");
  await visitor.close();
});

test("공개 문의는 누구나 보고 쓴 사람이 지운다", async ({ page, browser }) => {
  const content = `굽 높이가 얼마인가요? ${randomUUID().slice(0, 8)}`;
  await signUp(page);
  await openProduct(page, PRODUCT);
  const questions = page.getByRole("region", { name: /^상품 문의/ });
  await questions.getByRole("button", { name: "문의하기" }).click();
  await questions.getByLabel("문의 내용").fill(content);
  await questions.getByRole("button", { name: "등록하기" }).click();
  const row = questions.getByRole("listitem").filter({ hasText: content });
  await expect(row).toBeVisible();

  const visitor = await browser.newPage();
  await openProduct(visitor, PRODUCT);
  const seen = visitor.getByRole("region", { name: /^상품 문의/ }).getByRole("listitem").filter({ hasText: content });
  await expect(seen).toBeVisible();
  await expect(seen.getByRole("button", { name: "삭제" })).toHaveCount(0);
  await visitor.close();

  page.on("dialog", (dialog) => dialog.accept());
  await row.getByRole("button", { name: "삭제" }).click();
  await expect(row).toHaveCount(0);
});
