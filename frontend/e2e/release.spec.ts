import { randomUUID } from "node:crypto";
import { expect, test } from "@playwright/test";
import { placeOrder, signInAsAdmin, signUp } from "./helpers";

/** datetime-local 칸에 넣는 한국 시간 */
const seoulTime = (time: number) => new Date(time + 9 * 60 * 60 * 1000).toISOString().slice(0, 16);

test("한정 발매 상품은 발매 전에 살 수 없고 발매하면 정한 수량까지만 산다", async ({ page, browser }) => {
  const name = `한정 셔츠 ${randomUUID().slice(0, 8)}`;
  const admin = await browser.newPage();
  await signInAsAdmin(admin, "/admin/products/new");
  await admin.goto("/admin/products/new");
  await admin.getByLabel("브랜드").fill("소금창고");
  await admin.getByLabel("상품 이름").fill(name);
  await admin.getByLabel("정가(원)").fill("50000");
  await admin.getByLabel("설명").fill("한정 발매 테스트 상품입니다.");
  await admin.getByLabel("사이즈", { exact: true }).fill("M");
  await admin.getByLabel("재고", { exact: true }).fill("9");
  await admin.getByLabel("한정 발매로 등록").check();
  await admin.getByLabel("발매 시각(한국 시간)").fill("2099-12-31T12:00");
  await admin.getByLabel("1인당 구매 수량(개)").fill("2");
  await admin.getByRole("button", { name: "등록하기" }).click();
  await expect(admin.getByRole("heading", { level: 1, name })).toBeVisible();
  const shopUrl = `/products/${admin.url().split("/").pop()}`;

  await signUp(page);
  await page.goto(`/products?q=${encodeURIComponent(name)}`);
  await expect(page.getByRole("main").getByRole("link", { name })).toContainText("2099년 12월 31일 오후 12:00 발매");
  // 화면을 열어 둔 채 시각이 되면 버튼이 켜지고, 아직 이르면 서버가 막습니다.
  await page.clock.install();
  await page.goto(shopUrl);
  await expect(page.getByRole("button", { name: "발매 전" })).toBeDisabled();
  await page.clock.setFixedTime(new Date("2099-12-31T03:00:00Z"));
  await page.clock.runFor(1000);
  await page.getByRole("button", { name: "장바구니 담기" }).click();
  await expect(page.getByText("아직 판매를 시작하지 않은 상품입니다.")).toBeVisible();

  const opensAt = admin.getByLabel("발매 시각(한국 시간)").filter({ visible: true });
  await expect(opensAt).toHaveValue("2099-12-31T12:00");
  await opensAt.fill(seoulTime(Date.now() - 60 * 60 * 1000));
  await admin.getByRole("button", { name: "발매 조건 바꾸기" }).click();
  await expect(admin.getByText("한정 발매를 저장했습니다.")).toBeVisible();
  await admin.close();

  async function addOne() {
    await page.goto(shopUrl);
    await page.getByRole("button", { name: "장바구니 담기" }).click();
    await page.getByRole("link", { name: "장바구니 보기" }).click();
    await expect(page.getByRole("main")).toContainText("한 사람당 2개까지");
  }
  await addOne();
  await page.getByRole("button", { name: `${name} 수량 늘리기` }).click();
  await expect(page.getByRole("button", { name: `${name} 수량 늘리기` })).toBeDisabled();
  await placeOrder(page);

  await addOne();
  await page.getByRole("button", { name: "모의 결제로 주문하기" }).click();
  await expect(page.getByRole("alert").filter({ hasText: "이미 산 수량: 2개" })).toBeVisible();
});
