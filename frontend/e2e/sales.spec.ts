import { expect, test } from "@playwright/test";
import { addToCart, placeOrder, signInAsAdmin, signUp } from "./helpers";

test("관리자가 기간별 매출과 품절 임박 재고를 본다", async ({ page, browser }) => {
  await signUp(page);
  await addToCart(page, "롤탑 백팩");
  await placeOrder(page);

  const admin = await browser.newPage();
  await signInAsAdmin(admin, "/admin/sales");
  const summary = admin.getByRole("region", { name: "매출 요약" });
  await expect(summary).toContainText("순매출 계산");

  // 다른 테스트도 동시에 주문하므로 정확한 금액 대신 방금 주문이 들어갔는지만 봅니다.
  await admin.getByRole("button", { name: "오늘" }).click();
  await expect(admin.getByRole("button", { name: "오늘" })).toHaveAttribute("aria-pressed", "true");
  await expect(admin.getByRole("region", { name: "많이 팔린 상품" })).toContainText("롤탑 백팩");
  await admin.getByRole("group", { name: /일별 순매출 그래프/ }).press("End");
  await expect(admin.getByText(/^.*주문 [1-9]\d*건$/)).toBeVisible();

  await admin.getByLabel("시작일").fill("2020-01-01");
  await admin.getByLabel("종료일").fill("2020-01-31");
  await admin.getByRole("button", { name: "조회" }).click();
  await expect(summary).toContainText("2020-01-01 ~ 2020-01-31 순매출0원");
  await expect(admin.getByText("이 기간에는 매출이 없습니다.")).toBeVisible();

  await expect(admin.getByRole("heading", { name: /^품절 임박 \d+개$/ })).toBeVisible();
  await admin.close();
});
