import { randomUUID } from "node:crypto";
import { expect, test, type Page } from "@playwright/test";
import { signInAsAdmin, signUp } from "./helpers";

/** 관리자로 로그인해 정가 50,000원 상품을 등록하고 그 상품의 관리 화면에 머뭅니다. */
async function registerProduct(admin: Page, name: string) {
  await signInAsAdmin(admin, "/admin/products/new");
  await admin.getByLabel("브랜드").fill("소금창고");
  await admin.getByLabel("상품 이름").fill(name);
  await admin.getByLabel("정가(원)").fill("50000");
  await admin.getByLabel("설명").fill("시간을 정해 할인하는 상품입니다.");
  await admin.getByLabel("사이즈", { exact: true }).fill("M");
  await admin.getByLabel("재고", { exact: true }).fill("9");
  await admin.getByRole("button", { name: "등록하기" }).click();
  await expect(admin.getByRole("heading", { level: 1, name })).toBeVisible();
}

test("타임세일을 정하면 남은 시간과 세일 가격이 나오고, 끝나면 평소 가격으로 돌아온다", async ({ page, browser }) => {
  const name = `세일 셔츠 ${randomUUID().slice(0, 8)}`;
  const admin = await browser.newPage();
  admin.on("dialog", (dialog) => dialog.accept());
  await registerProduct(admin, name);
  const shopUrl = `/products/${admin.url().split("/").pop()}`;

  const sale = admin.getByRole("region", { name: "타임세일" });
  async function startSale() {
    await sale.getByLabel("타임세일 할인율(%)").fill("40");
    await sale.getByLabel("시작(한국 시간)").fill("2026-01-01T00:00");
    await sale.getByLabel("종료(한국 시간)").fill("2099-12-31T12:00");
    await sale.getByRole("button", { name: "타임세일 정하기" }).click();
    await expect(sale).toContainText("진행 중 40% 할인 30,000원");
  }
  async function endSale() {
    await sale.getByRole("button", { name: "지금 끝내기" }).click();
    await expect(sale).not.toContainText("진행 중");
  }
  await startSale();
  // 상품 정보에는 세일 할인율이 아니라 평소 할인율이 남아 있어야 저장해도 가격이 바뀌지 않습니다.
  await expect(admin.getByLabel("할인율(%)", { exact: true }).filter({ visible: true })).toHaveValue("0");

  await signUp(page);
  await page.goto(`/products?q=${encodeURIComponent(name)}`);
  const card = page.getByRole("main").getByRole("listitem").filter({ hasText: name });
  await expect(card).toContainText("40%30,000원");
  await expect(card).toContainText(/타임세일 [\d,]+일 \d+시간 남음/);

  // 세일 화면에는 세일 중인 상품만 모이고, 고른 조건은 세일 안에서만 찾습니다.
  await page.getByRole("banner").getByRole("link", { name: "세일", exact: true }).click();
  await expect(page.getByRole("heading", { level: 1, name: "타임세일" })).toBeVisible();
  const visibleCard = card.filter({ visible: true });
  await expect(visibleCard).toContainText("40%30,000원");
  const sorts = page.getByRole("navigation", { name: "정렬" }).filter({ visible: true });
  await expect(sorts.getByRole("link", { name: "마감 임박순" })).toHaveAttribute("aria-current", "true");
  await sorts.getByRole("link", { name: "낮은 가격순" }).click();
  await expect(page).toHaveURL(/\/sale\?sort=PRICE_ASC/);
  await expect(visibleCard).toBeVisible();
  await page.goto("/sale?maxPrice=1");
  await expect(page.getByRole("main").getByText("지금 이 조건으로 세일 중인 상품이 없습니다")).toBeVisible();
  await page.getByRole("link", { name: "세일 상품 모두 보기" }).click();
  await expect(visibleCard).toBeVisible();

  // 화면을 열어 둔 채 끝나는 시각이 되면 새로고침하지 않아도 평소 가격이 됩니다.
  await page.clock.install({ time: new Date("2099-12-31T02:59:00Z") });
  await page.goto(shopUrl);
  const main = page.getByRole("main");
  await expect(main).toContainText(/타임세일 00:00:\d\d 남음/);
  await expect(main).toContainText("30,000원");
  await endSale();
  await page.clock.runFor(70_000);
  await expect(main).toContainText("50,000원");
  await expect(main).not.toContainText("타임세일");
  await page.goto("/sale");
  await expect(page.getByRole("heading", { level: 1, name: "타임세일" })).toBeVisible();
  await expect(page.getByRole("status")).toHaveCount(0);
  await expect(main).not.toContainText(name);

  // 세일 가격을 보던 장바구니에서 세일이 끝난 뒤에 주문하면 바뀐 금액을 먼저 보여 줍니다.
  await startSale();
  await page.clock.setSystemTime(new Date());
  await page.goto(shopUrl);
  await page.getByRole("button", { name: "장바구니 담기" }).click();
  await page.getByRole("link", { name: "장바구니 보기" }).click();
  await expect(main).toContainText(/타임세일 .+ 남음/);
  await expect(main).toContainText("30,000원");
  await endSale();
  await page.getByLabel("받는 분").fill("김하나");
  await page.getByLabel("연락처").fill("010-1234-5678");
  await page.getByLabel("주소").fill("서울시 테스트로 1");
  await page.getByRole("button", { name: "모의 결제로 주문하기" }).click();
  await expect(page.getByRole("alert").filter({ hasText: "상품 가격이 바뀌었습니다" })).toBeVisible();
  await expect(main).toContainText("50,000원");
  await admin.close();
});

/** 지금부터 hours시간 뒤를 한국 시간 입력칸의 형식으로 바꿉니다. */
const koreanInput = (hours: number) => new Date(Date.now() + (hours + 9) * 3_600_000).toISOString().slice(0, 16);

test("홈에는 사흘 안에 끝나는 타임세일만 나온다", async ({ page, browser }) => {
  const name = `마감 셔츠 ${randomUUID().slice(0, 8)}`;
  const admin = await browser.newPage();
  admin.on("dialog", (dialog) => dialog.accept());
  await registerProduct(admin, name);
  const sale = admin.getByRole("region", { name: "타임세일" });
  async function startSale(rate: string, hoursLeft: number) {
    await sale.getByLabel("타임세일 할인율(%)").fill(rate);
    await sale.getByLabel("시작(한국 시간)").fill("2026-01-01T00:00");
    await sale.getByLabel("종료(한국 시간)").fill(koreanInput(hoursLeft));
    await sale.getByRole("button", { name: "타임세일 정하기" }).click();
    await expect(sale).toContainText(`진행 중 ${rate}% 할인`);
  }
  const shelf = page.getByRole("region", { name: "곧 끝나는 세일" });

  await startSale("30", 5 * 24);
  await page.goto("/");
  await expect(page.getByRole("main").getByRole("listitem").first()).toBeVisible();
  await expect(shelf.filter({ hasText: name })).toHaveCount(0);

  await sale.getByRole("button", { name: "지금 끝내기" }).click();
  await expect(sale).not.toContainText("진행 중");
  await startSale("40", 2);
  await page.goto("/");
  const card = shelf.getByRole("listitem").filter({ hasText: name });
  await expect(card).toContainText("40%30,000원");
  await expect(card).toContainText(/타임세일 0[12]:\d\d:\d\d 남음/);
  await shelf.getByRole("link", { name: "세일 모두 보기" }).click();
  await expect(page.getByRole("heading", { level: 1, name: "타임세일" })).toBeVisible();

  await sale.getByRole("button", { name: "지금 끝내기" }).click();
  await expect(sale).not.toContainText("진행 중");
  await page.goto("/");
  await expect(page.getByRole("heading", { name: "많이 팔린 옷" })).toBeVisible();
  await expect(shelf.filter({ hasText: name })).toHaveCount(0);
  await admin.close();
});
