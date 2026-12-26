import { randomUUID } from "node:crypto";
import { expect, test, type Page } from "@playwright/test";
import { signUp } from "./helpers";

/** 임시 DB로 켠 서버(bootTestRun)에만 있는 계정입니다. */
async function signInAsAdmin(page: Page, next: string) {
  await page.goto(`/login?next=${next}`);
  await page.getByLabel("이메일").fill("admin@example.com");
  await page.getByLabel("비밀번호").fill("admin-pass-1");
  await page.getByRole("main").getByRole("button", { name: "로그인" }).click();
  await expect(page.getByRole("link", { name: "관리", exact: true })).toBeVisible();
}

test("일반 회원은 관리 화면을 볼 수 없다", async ({ page }) => {
  await signUp(page);
  await expect(page.getByRole("link", { name: "관리", exact: true })).toHaveCount(0);
  await page.goto("/admin/products");
  await expect(page.getByText("관리자만 볼 수 있는 화면입니다.")).toBeVisible();
});

test("관리자가 상품을 등록하고 재고와 가격을 바꾸고 판매를 멈춘다", async ({ page }) => {
  const name = `테스트 셔츠 ${randomUUID().slice(0, 8)}`;
  await signInAsAdmin(page, "/admin/products");
  await page.getByRole("link", { name: "상품 등록" }).click();
  await page.getByLabel("브랜드").fill("소금창고");
  await page.getByLabel("상품 이름").fill(name);
  await page.getByLabel("정가(원)").fill("50000");
  await page.getByLabel("설명").fill("테스트로 만든 상품입니다.");
  await page.getByLabel("사이즈", { exact: true }).fill("M");
  await page.getByLabel("재고", { exact: true }).fill("3");
  await page.getByRole("button", { name: "등록하기" }).click();
  await expect(page.getByRole("heading", { level: 1, name })).toBeVisible();

  const main = page.getByRole("main");
  await page.getByLabel("M 재고 증감").fill("5");
  await page.getByRole("button", { name: "M 재고 반영" }).click();
  await expect(main.getByRole("listitem").filter({ hasText: "8개" })).toBeVisible();

  await page.getByLabel("할인율(%)").filter({ visible: true }).fill("20");
  await page.getByRole("button", { name: "저장하기" }).click();
  await expect(main).toContainText("저장했습니다.");

  await page.getByRole("link", { name: "상점에서 보기" }).click();
  await expect(page.getByRole("heading", { level: 1, name })).toBeVisible();
  await expect(main).toContainText("40,000원");
  const shopUrl = page.url();

  await page.goBack();
  await page.getByRole("button", { name: "판매 중지하기" }).click();
  await expect(page.getByRole("button", { name: "다시 판매하기" })).toBeVisible();
  await page.goto(shopUrl);
  await expect(page.getByRole("heading", { name: "찾는 페이지가 없습니다" })).toBeVisible();
});

test("관리자가 쿠폰을 발행하고 발급을 멈춘다", async ({ page }) => {
  const name = `테스트 쿠폰 ${randomUUID().slice(0, 8)}`;
  await signInAsAdmin(page, "/admin/coupons");
  await page.getByLabel("쿠폰 이름").fill(name);
  await page.getByLabel("할인 방식").selectOption("PERCENT");
  await page.getByLabel("할인율(%)").fill("15");
  await page.getByLabel("수량(장)").fill("10");
  await page.getByLabel("만료 시각(한국 시간)").fill("2099-12-31T23:59");
  await page.getByRole("button", { name: "발행하기" }).click();
  const row = page.getByRole("main").getByRole("listitem").filter({ hasText: name });
  await expect(row).toContainText("0 / 10장 발급");
  await expect(row).toContainText("2099년 12월 31일");

  page.on("dialog", (dialog) => dialog.accept());
  await row.getByRole("button", { name: `${name} 발급 중지` }).click();
  await expect(row).toContainText("발급 종료");
  await page.goto("/coupons");
  await expect(page.getByRole("button", { name: `${name} 소진` })).toBeDisabled();
});
