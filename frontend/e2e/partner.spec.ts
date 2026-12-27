import { randomUUID } from "node:crypto";
import { expect, test } from "@playwright/test";
import { addToCart, placeOrder, signInAsAdmin, signUp } from "./helpers";

test("초대받은 담당자가 자기 브랜드의 상품을 팔고 배송과 반품을 처리한다", async ({ page, browser }) => {
  const brand = `입점 ${randomUUID().slice(0, 8)}`;
  const product = `${brand} 셔츠`;
  const other = "데일리 캔버스 토트";

  const admin = await browser.newPage();
  admin.on("dialog", (dialog) => dialog.accept());
  await signInAsAdmin(admin, "/admin/brands");
  await admin.getByLabel("새 브랜드 이름").fill(brand);
  await admin.getByRole("button", { name: "추가" }).click();
  await expect(admin.getByRole("status").filter({ hasText: "추가했습니다" })).toBeVisible();
  await admin.getByLabel("브랜드 찾기").fill(brand);
  await admin.getByRole("button", { name: "찾기" }).click();
  await admin.getByRole("button", { name: `${brand} 초대 링크 만들기` }).click();
  const link = await admin.getByRole("textbox", { name: "초대 링크" }).inputValue();

  // 로그인하지 않고 링크를 열면 가입한 뒤 초대 화면으로 돌아옵니다.
  const partner = await browser.newPage();
  partner.on("dialog", (dialog) => dialog.accept());
  await partner.goto(link);
  await partner.getByRole("main").getByRole("link", { name: "회원가입" }).click();
  await expect(partner).toHaveURL(/\/signup/);
  await signUp(partner);
  await expect(partner.getByRole("heading", { name: `${brand} 담당자 초대` })).toBeVisible();
  await expect(partner.getByRole("link", { name: "브랜드 관리" })).toHaveCount(0);
  await partner.getByRole("button", { name: "담당자 되기" }).click();
  await expect(partner.getByRole("heading", { name: "상품 관리" })).toBeVisible();
  await expect(partner.getByRole("banner").getByRole("link", { name: "브랜드 관리" })).toBeVisible();

  await partner.getByRole("link", { name: "상품 등록" }).click();
  await expect(partner.getByRole("heading", { name: "상품 등록" })).toBeVisible();
  await expect(partner.getByLabel("브랜드", { exact: true }).filter({ visible: true })).toHaveCount(0);
  await partner.getByLabel("상품 이름").fill(product);
  await partner.getByLabel("정가(원)").fill("30000");
  await partner.getByLabel("설명").fill("담당자가 등록한 상품입니다.");
  await partner.getByLabel("사이즈", { exact: true }).fill("M");
  await partner.getByLabel("재고", { exact: true }).fill("3");
  await partner.getByRole("button", { name: "등록하기" }).click();
  await expect(partner.getByRole("heading", { level: 1, name: product })).toBeVisible();
  await partner.getByLabel("M 재고 증감").fill("2");
  await partner.getByRole("button", { name: "M 재고 반영" }).click();
  await expect(partner.getByRole("main").getByRole("listitem").filter({ hasText: "5개" })).toBeVisible();

  await signUp(page);
  await addToCart(page, product);
  await addToCart(page, other);
  await placeOrder(page);
  const orderId = page.url().split("/").pop();
  const mine = page.getByRole("region", { name: `${brand} 배송` });
  await expect(mine).toContainText("결제 완료");

  const menu = partner.getByRole("navigation", { name: "브랜드 관리 메뉴" });
  await menu.getByRole("link", { name: "주문" }).click();
  const row = partner.getByRole("main").getByRole("listitem").filter({ hasText: `주문 ${orderId},` });
  await expect(row).toContainText(product);
  await expect(row).not.toContainText(other);
  await expect(row).toContainText("30,000원");
  for (const step of ["배송 준비 시작", "배송 시작", "배송 완료"]) {
    await row.getByRole("button", { name: step }).click();
  }
  await expect(row.getByRole("button")).toHaveCount(0);

  await page.reload();
  await expect(mine.getByRole("heading")).toContainText("배송 완료");
  await expect(page.getByRole("region", { name: "소금창고 배송" }).getByRole("heading")).toContainText("결제 완료");
  await expect(page.getByRole("button", { name: "주문 취소" })).toHaveCount(0);
  await expect(page.getByRole("button", { name: `${other} 반품 신청` })).toHaveCount(0);
  await page.getByRole("button", { name: `${product} 반품 신청` }).click();
  await page.getByLabel("반품 사유").selectOption({ label: "단순 변심" });
  await page.getByRole("button", { name: "신청하기" }).click();
  await expect(mine).toContainText("반품 신청됨");

  await menu.getByRole("link", { name: "반품·교환" }).click();
  await partner.getByRole("button", { name: "반품 완료" }).click();
  await expect(partner.getByRole("status").filter({ hasText: "완료했습니다" })).toBeVisible();
  await menu.getByRole("link", { name: "매출" }).click();
  const summary = partner.getByRole("region", { name: "매출 요약" });
  await expect(summary).toContainText("상품 금액30,000원");
  await expect(summary).toContainText("반품한 상품-30,000원");
  await expect(summary).not.toContainText("쿠폰 할인");

  // 관리자는 담당자가 없는 브랜드의 배송을 따로 넘길 수 있습니다.
  await admin.goto("/admin/orders");
  const order = admin.getByRole("main").getByRole("listitem").filter({ hasText: `주문 ${orderId},` });
  await expect(order.getByRole("group", { name: `${brand} 배송` })).toContainText("배송 완료");
  await order.getByRole("button", { name: "소금창고 배송 준비 시작" }).click();
  await expect(order.getByRole("button", { name: "소금창고 배송 시작" })).toBeVisible();

  await admin.goto("/admin/brands");
  await admin.getByLabel("브랜드 찾기").fill(brand);
  await admin.getByRole("button", { name: "찾기" }).click();
  // 검색 결과가 나오기 전에는 다른 브랜드의 담당자도 보이므로 이 브랜드의 목록에서 누릅니다.
  const managers = admin.getByRole("list", { name: `${brand} 담당자` });
  await managers.getByRole("button", { name: "김하나 담당 해제" }).click();
  await expect(admin.getByText("담당자가 없습니다.")).toBeVisible();
  await partner.reload();
  await expect(partner.getByText("브랜드 담당자만 볼 수 있는 화면입니다.")).toBeVisible();
  await admin.close();
  await partner.close();
});
