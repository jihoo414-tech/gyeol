import { randomUUID } from "node:crypto";
import { expect, test } from "@playwright/test";
import { openProduct, signInAsAdmin, signUp } from "./helpers";

test("희망 가격을 걸어 두면 그 가격에 살 수 있게 됐을 때 알려 준다", async ({ page, browser }) => {
  const name = `희망 셔츠 ${randomUUID().slice(0, 8)}`;
  const admin = await browser.newPage();
  await signInAsAdmin(admin, "/admin/products/new");
  await admin.getByLabel("브랜드").fill("소금창고");
  await admin.getByLabel("상품 이름").fill(name);
  await admin.getByLabel("정가(원)").fill("50000");
  await admin.getByLabel("설명").fill("희망 가격 테스트 상품입니다.");
  await admin.getByLabel("사이즈", { exact: true }).fill("M");
  await admin.getByLabel("재고", { exact: true }).fill("3");
  await admin.getByRole("button", { name: "등록하기" }).click();
  await expect(admin.getByRole("heading", { level: 1, name })).toBeVisible();

  await signUp(page);
  await openProduct(page, name);
  const box = page.getByRole("region", { name: "희망 가격 알림" });
  await expect(box).toContainText("지금 내 구매가");
  await box.getByLabel("희망 가격(원)").fill("50000");
  await box.getByRole("button", { name: "알림 신청" }).click();
  await expect(box.getByRole("status")).toContainText("낮게 적어 주세요");
  await box.getByLabel("희망 가격(원)").fill("1000");
  await box.getByRole("button", { name: "알림 신청" }).click();
  await expect(box).toContainText("M 사이즈가 1,000원 이하가 되기를 기다리는 중");

  const bell = page.getByRole("banner").getByRole("link", { name: /^알림/ });
  await bell.click();
  const row = page.getByRole("main").getByRole("listitem").filter({ hasText: name });
  await expect(row).toContainText("희망 1,000원");
  await expect(row).not.toContainText("새 알림");

  // 상품 등록 화면이 숨은 채 남아 있어 보이는 칸만 고릅니다.
  await admin.getByLabel("정가(원)").filter({ visible: true }).fill("1000");
  await admin.getByRole("button", { name: "저장하기" }).click();
  await expect(async () => {
    await page.goto("/");
    await expect(bell).toHaveText(/알림 1$/, { timeout: 1000 });
  }).toPass({ timeout: 15_000 });
  await admin.close();

  await bell.click();
  // 홈 화면에도 같은 상품이 있어 알림 화면으로 바뀐 뒤에 찾습니다.
  await expect(page.getByRole("heading", { level: 1, name: "알림" })).toBeVisible();
  await expect(row).toContainText("새 알림");
  await expect(row).toContainText("이 됐습니다");
  await expect(bell).toHaveText(/알림$/);
  await page.getByRole("button", { name: `${name} M 희망 가격 알림 삭제` }).click();
  await expect(page.getByText("신청한 희망 가격 알림이 없습니다")).toBeVisible();
});
