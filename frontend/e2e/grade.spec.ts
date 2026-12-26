import { randomUUID } from "node:crypto";
import { expect, test } from "@playwright/test";
import { deliverAsAdmin, openProduct, placeOrder, signInAsAdmin, signUp } from "./helpers";

test("구매 금액이 쌓이면 등급이 올라 등급 쿠폰을 받는다", async ({ page, browser }) => {
  const coupon = `실버 쿠폰 ${randomUUID().slice(0, 8)}`;
  const admin = await browser.newPage();
  await signInAsAdmin(admin, "/admin/coupons");
  await admin.getByLabel("쿠폰 이름").fill(coupon);
  await admin.getByLabel("할인 금액(원)").fill("1000");
  await admin.getByLabel("수량(장)").fill("10");
  await admin.getByLabel("받을 수 있는 회원").selectOption({ label: "실버 등급부터" });
  await admin.getByLabel("만료 시각(한국 시간)").fill("2099-12-31T23:59");
  await admin.getByRole("button", { name: "발행하기" }).click();
  await expect(admin.getByRole("listitem").filter({ hasText: coupon })).toContainText("실버 등급부터 받을 수 있음");
  await admin.close();

  await signUp(page, "/grade");
  const mine = page.getByRole("region", { name: "내 등급" });
  await expect(mine).toContainText("브론즈");
  await expect(mine).toContainText("200,000원 더 구매하면 실버 등급이 됩니다.");
  await page.getByRole("link", { name: "등급 쿠폰 보러 가기" }).click();
  await expect(page.getByRole("button", { name: `${coupon} 등급 부족` })).toBeDisabled();

  await openProduct(page, "소프트 울 하프 코트");
  await page.getByRole("radio", { name: /^S/ }).check({ force: true });
  await page.getByRole("button", { name: "장바구니 담기" }).click();
  await page.getByRole("link", { name: "장바구니 보기" }).click();
  await placeOrder(page);
  await expect(page.getByRole("main")).toContainText("2,601원");
  await deliverAsAdmin(browser, page.url().split("/").pop());

  await page.goto("/grade");
  await expect(mine).toContainText("실버");
  await expect(mine).toContainText("260,100원");
  await page.goto("/points");
  await expect(page.getByRole("main")).toContainText("결제 금액의 2%");
  await page.goto("/coupons");
  await page.getByRole("button", { name: `${coupon} 받기` }).click();
  await expect(page.getByRole("button", { name: `${coupon} 받음` })).toBeVisible();
});
