import { expect, test } from "@playwright/test";
import { addToCart, deliverAsAdmin, openProduct, placeOrder, signUp } from "./helpers";

test("구매와 리뷰로 쌓은 적립금을 쓰고 취소하면 돌려받는다", async ({ page, browser }) => {
  const name = "데일리 캔버스 토트";
  const main = page.getByRole("main");
  const history = page.getByRole("list", { name: "적립금 내역" }).getByRole("listitem");
  await signUp(page, "/points");
  await expect(main).toContainText("아직 적립금 내역이 없습니다.");

  await addToCart(page, name);
  await expect(page.getByLabel("적립금", { exact: true })).toBeDisabled();
  await placeOrder(page);
  await expect(main).toContainText("(배송이 모두 끝나면 적립)");
  const orderId = page.url().split("/").pop();

  await (await deliverAsAdmin(browser, orderId)).close();

  await openProduct(page, name);
  await page.getByText("5점", { exact: true }).click();
  await page.getByLabel("내용").fill("튼튼합니다.");
  await page.getByRole("button", { name: "등록하기" }).click();
  await expect(page.getByRole("heading", { name: "내가 쓴 리뷰" })).toBeVisible();

  await page.getByRole("banner").getByRole("link", { name: "적립금" }).click();
  await expect(history).toHaveCount(2);
  await expect(history.first()).toContainText("리뷰 적립");
  await expect(history.first()).toContainText("+500원");
  const balance = await main.locator("strong").first().innerText();

  await addToCart(page, name);
  await page.getByRole("button", { name: "모두 사용" }).click();
  await expect(main).toContainText(`−${balance}`);
  await page.getByLabel("적립금", { exact: true }).fill("300");
  await expect(main).toContainText("−300원");
  await page.getByRole("button", { name: "모의 결제로 주문하기" }).click();
  await expect(page.getByRole("heading", { name: "주문이 완료됐습니다" })).toBeVisible();
  await expect(main).toContainText("−300원");

  page.on("dialog", (dialog) => dialog.accept());
  await page.getByRole("button", { name: "주문 취소" }).click();
  await expect(main).toContainText("−300원 (돌려드렸습니다)");
  await page.getByRole("banner").getByRole("link", { name: "적립금" }).click();
  await expect(history).toHaveCount(4);
  await expect(main.locator("strong").first()).toHaveText(balance);
});

test("판매를 멈춘 상품의 적립금 내역에는 상품 링크가 없다", async ({ page }) => {
  const entry = { type: "REVIEW_REWARD", amount: 500, orderId: null, createdAt: "2026-01-01T00:00:00Z" };
  const items = [
    { ...entry, id: 2, productId: 2, productOnSale: false },
    { ...entry, id: 1, productId: 1, productOnSale: true },
  ];
  await page.route("**/api/points?page=*", (route) =>
    route.fulfill({
      json: { balance: 1000, rewardPercent: 1, reviewReward: 500, history: { items, page: 0, totalPages: 1, totalItems: 2 } },
    }),
  );
  await signUp(page, "/points");
  const history = page.getByRole("list", { name: "적립금 내역" }).getByRole("listitem");
  await expect(history.first()).toContainText("판매를 멈춘 상품");
  await expect(history.first().getByRole("link")).toHaveCount(0);
  await expect(history.last().getByRole("link", { name: "상품 보기" })).toBeVisible();
});
