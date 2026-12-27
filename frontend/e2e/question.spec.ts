import { randomUUID } from "node:crypto";
import { expect, test } from "@playwright/test";
import { openProduct, signInAsAdmin, signUp } from "./helpers";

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
  await signInAsAdmin(admin, "/admin/questions");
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

test("브랜드 담당자가 자기 상품의 비밀글에 답한다", async ({ page, browser }) => {
  const brand = "오후네시";
  const content = `볼이 좁은 편인가요? ${randomUUID().slice(0, 8)}`;
  const admin = await browser.newPage();
  await signInAsAdmin(admin, "/admin/brands");
  await admin.getByLabel("브랜드 찾기").fill(brand);
  await admin.getByRole("button", { name: "찾기" }).click();
  await admin.getByRole("button", { name: `${brand} 초대 링크 만들기` }).click();
  const link = await admin.getByRole("textbox", { name: "초대 링크" }).inputValue();
  await admin.close();

  await signUp(page);
  await openProduct(page, PRODUCT);
  const questions = page.getByRole("region", { name: /^상품 문의/ });
  await questions.getByRole("button", { name: "문의하기" }).click();
  await questions.getByLabel("문의 내용").fill(content);
  await questions.getByLabel(/비밀글로 쓰기/).check();
  await questions.getByRole("button", { name: "등록하기" }).click();
  const asked = questions.getByRole("listitem").filter({ hasText: content });
  await expect(asked).toBeVisible();

  const partner = await browser.newPage();
  await signUp(partner);
  await partner.goto(link);
  await partner.getByRole("button", { name: "담당자 되기" }).click();
  const menu = partner.getByRole("navigation", { name: "브랜드 관리 메뉴" });
  await menu.getByRole("link", { name: "문의" }).click();
  // 앞 화면인 상품 목록에도 "전체" 버튼이 있고 숨은 채 남으므로 문의 화면의 것을 고릅니다.
  await partner.getByRole("group", { name: "답변 상태" }).getByRole("button", { name: "전체" }).click();
  const row = partner.getByRole("main").getByRole("listitem").filter({ hasText: content });
  await row.getByLabel("답변").fill("보통 볼입니다.");
  await row.getByRole("button", { name: "답변 등록하기" }).click();
  await expect(row).toContainText("답변 완료");
  await partner.close();

  await page.reload();
  await expect(asked).toContainText("보통 볼입니다.");
});
