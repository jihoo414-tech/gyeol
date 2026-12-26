import { randomUUID } from "node:crypto";
import { expect, test } from "@playwright/test";
import { openProduct, signInAsAdmin, signUp } from "./helpers";

test("품절된 사이즈에 알림을 신청하면 재고가 들어왔을 때 알려 준다", async ({ page, browser }) => {
  const name = `품절 셔츠 ${randomUUID().slice(0, 8)}`;
  const admin = await browser.newPage();
  await signInAsAdmin(admin, "/admin/products/new");
  await admin.getByLabel("브랜드").fill("소금창고");
  await admin.getByLabel("상품 이름").fill(name);
  await admin.getByLabel("정가(원)").fill("50000");
  await admin.getByLabel("설명").fill("재입고 알림 테스트 상품입니다.");
  await admin.getByLabel("사이즈", { exact: true }).fill("M");
  await admin.getByLabel("재고", { exact: true }).fill("0");
  await admin.getByRole("button", { name: "등록하기" }).click();
  await expect(admin.getByRole("heading", { level: 1, name })).toBeVisible();

  // 로그인하지 않고 신청하면 가입한 뒤 보던 상품으로 돌아옵니다.
  await openProduct(page, name);
  await page.getByRole("button", { name: "재입고 알림 신청" }).click();
  await page.getByRole("main").getByRole("link", { name: "회원가입" }).click();
  await expect(page).toHaveURL(/\/signup\?next=/);
  await signUp(page);
  await expect(page.getByRole("heading", { level: 1, name })).toBeVisible();

  await page.getByRole("button", { name: "재입고 알림 신청" }).click();
  await expect(page.getByText("M 사이즈가 들어오면 알려 드리겠습니다.")).toBeVisible();
  await page.reload();
  await expect(page.getByRole("button", { name: "재입고 알림 신청 취소" })).toBeVisible();

  const bell = page.getByRole("banner").getByRole("link", { name: /^재입고 알림/ });
  await bell.click();
  const row = page.getByRole("main").getByRole("listitem").filter({ hasText: name });
  await expect(row).toContainText("재고를 기다리는 중");

  await admin.getByLabel("M 재고 증감").fill("2");
  await admin.getByRole("button", { name: "M 재고 반영" }).click();
  await expect(admin.getByRole("main").getByRole("listitem").filter({ hasText: "2개" })).toBeVisible();
  await admin.close();

  await page.goto("/");
  await expect(bell).toHaveText(/알림 1$/);
  await bell.click();
  // 홈 화면의 최근 본 상품에도 같은 상품이 있어 알림 화면으로 바뀐 뒤에 찾습니다.
  await expect(page.getByRole("heading", { level: 1, name: "재입고 알림" })).toBeVisible();
  await expect(row).toContainText("새 알림");
  await expect(row).toContainText("재입고됨, 남은 수량 2개");
  await expect(bell).toHaveText(/알림$/);

  await row.getByRole("link").click();
  await page.getByRole("button", { name: "장바구니 담기" }).click();
  await expect(page.getByText("장바구니에 담았습니다.")).toBeVisible();

  await page.goto("/restock-alerts");
  await page.getByRole("button", { name: `${name} M 알림 삭제` }).click();
  await expect(page.getByText("신청한 재입고 알림이 없습니다.")).toBeVisible();
});
