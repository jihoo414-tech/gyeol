import { expect, test } from "@playwright/test";
import { addToCart, placeOrder, signUp } from "./helpers";

test("배송지를 추가하고 고치고 기본으로 정하고 지운다", async ({ page }) => {
  await signUp(page, "/addresses");
  await page.goto("/addresses");
  const rows = page.getByRole("main").getByRole("listitem");
  for (const [name, address] of [
    ["김하나", "서울시 집길 1"],
    ["김회사", "서울시 회사길 2"],
  ]) {
    await page.getByRole("button", { name: "배송지 추가" }).click();
    await page.getByLabel("받는 분").fill(name);
    await page.getByLabel("연락처").fill("010-1234-5678");
    await page.getByLabel("주소").fill(address);
    await page.getByRole("button", { name: "저장하기" }).click();
    await expect(rows.filter({ hasText: address })).toBeVisible();
  }
  await expect(rows.first()).toContainText("집길 1");
  await expect(rows.first()).toContainText("기본 배송지");

  await page.getByRole("button", { name: "서울시 회사길 2 기본 배송지로 정하기" }).click();
  await expect(rows.first()).toContainText("회사길 2");

  await page.getByRole("button", { name: "서울시 회사길 2 수정" }).click();
  await expect(page.getByLabel("받는 분")).toHaveValue("김회사");
  await page.getByLabel("주소").fill("서울시 회사길 3");
  await page.getByRole("button", { name: "저장하기" }).click();
  await expect(rows.first()).toContainText("회사길 3");

  page.on("dialog", (dialog) => dialog.accept());
  await page.getByRole("button", { name: "서울시 회사길 3 삭제" }).click();
  await expect(rows).toHaveCount(1);
  await expect(rows.first()).toContainText("집길 1");
  await expect(rows.first()).toContainText("기본 배송지");
});

test("주문하며 저장한 배송지를 다음 주문에서 고른다", async ({ page }) => {
  const main = page.getByRole("main");
  await signUp(page);
  await addToCart(page, "롤탑 백팩");
  await placeOrder(page);

  // 저장한 배송지가 기본으로 골라져 있어 바로 주문할 수 있습니다.
  await addToCart(page, "롤탑 백팩");
  await expect(page.getByRole("radio", { name: /서울시 테스트로 1/ })).toBeChecked();
  await expect(page.getByLabel("받는 분")).toHaveCount(0);

  // 새 주소를 저장하지 않고 한 번만 씁니다.
  await page.getByRole("radio", { name: "새 배송지 입력" }).check();
  await page.getByLabel("받는 분").fill("김친구");
  await page.getByLabel("연락처").fill("010-9999-8888");
  await page.getByLabel("주소").fill("부산시 선물로 9");
  await page.getByLabel("다음에도 쓰도록 저장").uncheck();
  await page.getByRole("button", { name: "모의 결제로 주문하기" }).click();
  await expect(page.getByRole("heading", { name: "주문이 완료됐습니다" })).toBeVisible();
  await expect(main).toContainText("부산시 선물로 9");

  await addToCart(page, "롤탑 백팩");
  await expect(page.getByRole("radio")).toHaveCount(2);
  await page.getByRole("button", { name: "모의 결제로 주문하기" }).click();
  await expect(page.getByRole("heading", { name: "주문이 완료됐습니다" })).toBeVisible();
  await expect(main).toContainText("서울시 테스트로 1");
});
