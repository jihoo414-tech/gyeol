import { randomUUID } from "node:crypto";
import { expect, test } from "@playwright/test";
import { addToCart, deliverAsAdmin, placeOrder, signInAsAdmin, signUp } from "./helpers";

test("관리자가 정한 수수료를 빼고 담당자에게 정산할 금액을 보여 준다", async ({ page, browser }) => {
  const brand = `정산 ${randomUUID().slice(0, 8)}`;
  const product = `${brand} 셔츠`;

  const admin = await browser.newPage();
  await signInAsAdmin(admin, "/admin/products/new");
  await admin.getByLabel("브랜드", { exact: true }).fill(brand);
  await admin.getByLabel("상품 이름").fill(product);
  await admin.getByLabel("정가(원)").fill("30000");
  await admin.getByLabel("설명").fill("정산을 확인할 상품입니다.");
  await admin.getByLabel("사이즈", { exact: true }).fill("M");
  await admin.getByLabel("재고", { exact: true }).fill("3");
  await admin.getByRole("button", { name: "등록하기" }).click();
  await expect(admin.getByRole("heading", { level: 1, name: product })).toBeVisible();

  await admin.goto("/admin/brands");
  await admin.getByLabel("브랜드 찾기").fill(brand);
  await admin.getByRole("button", { name: "찾기" }).click();
  await expect(admin.getByLabel(`${brand} 수수료율(%)`)).toHaveValue("20");
  await admin.getByLabel(`${brand} 수수료율(%)`).fill("15");
  await admin.getByRole("button", { name: `${brand} 수수료율 저장` }).click();
  await expect(admin.getByText("수수료율을 15%로 저장했습니다.")).toBeVisible();
  await admin.getByRole("button", { name: `${brand} 초대 링크 만들기` }).click();
  const link = await admin.getByRole("textbox", { name: "초대 링크" }).inputValue();

  await signUp(page);
  await addToCart(page, product);
  await placeOrder(page);
  await (await deliverAsAdmin(browser, page.url().split("/").pop())).close();

  // 반품 신청 기간이 남아 있으므로 아직 정산하지 않고 예정 금액으로만 보여 줍니다.
  const partner = await browser.newPage();
  await signUp(partner);
  await partner.goto(link);
  await partner.getByRole("button", { name: "담당자 되기" }).click();
  await partner.getByRole("navigation", { name: "브랜드 관리 메뉴" }).getByRole("link", { name: "정산" }).click();
  const summary = partner.getByRole("region", { name: "정산 요약" });
  await expect(summary).toContainText("아직 확정 전25,500원");
  await expect(summary).toContainText("지금 수수료율15%");
  await expect(summary).toContainText("정산 금액 (집계 중)0원");
  await expect(partner.getByRole("button", { name: "다음 달" })).toBeDisabled();
  await partner.getByRole("button", { name: "이전 달" }).click();
  await expect(summary).not.toContainText("집계 중");
  await expect(partner.getByText("이 달에 확정한 주문이 없습니다.")).toBeVisible();

  await admin.getByRole("navigation", { name: "관리 메뉴" }).getByRole("link", { name: "정산" }).click();
  await expect(admin.getByRole("heading", { level: 1, name: "정산" }).filter({ visible: true })).toBeVisible();
  await expect(admin.getByText("판매 수수료").filter({ visible: true })).toBeVisible();
  await admin.close();
  await partner.close();
});
