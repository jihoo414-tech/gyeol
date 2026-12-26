import { expect, test, type Page } from "@playwright/test";
import { addToCart, deliverAsAdmin, placeOrder, signUp } from "./helpers";

const TOTE = "데일리 캔버스 토트";
const BACKPACK = "롤탑 백팩";

const header = (page: Page, name: string) => page.getByRole("banner").getByRole("link", { name });

test("쿠폰과 적립금을 함께 쓴 주문을 일부 반품하면 환불, 적립금, 등급이 서로 맞는다", async ({ page, browser }) => {
  test.slow();
  const main = page.getByRole("main");
  page.on("dialog", (dialog) => dialog.accept());
  await signUp(page, "/coupons");
  await page.getByRole("button", { name: "첫 구매 5,000원 할인 받기" }).click();
  await expect(page.getByRole("button", { name: "첫 구매 5,000원 할인 받음" })).toBeVisible();

  // 40,500원을 사서 1%인 405원을 쌓습니다.
  await addToCart(page, TOTE);
  await placeOrder(page);
  await (await deliverAsAdmin(browser, page.url().split("/").pop())).close();

  // 40,500 + 84,000 - 5,000 - 400 = 119,100원
  await addToCart(page, TOTE);
  await addToCart(page, BACKPACK);
  await page.getByLabel("쿠폰").selectOption({ label: "첫 구매 5,000원 할인" });
  await page.getByLabel("적립금", { exact: true }).fill("400");
  await expect(main).toContainText("119,100원");
  await page.getByRole("button", { name: "모의 결제로 주문하기" }).click();
  await expect(page.getByRole("heading", { name: "주문이 완료됐습니다" })).toBeVisible();
  const orderId = page.url().split("/").pop();

  // 남아 있던 장바구니 화면이 다음 주문에 적립금을 저절로 쓰지 않아야 합니다.
  await header(page, "가방").click();
  const card = main.getByRole("link", { name: BACKPACK }).filter({ visible: true, hasNotText: "리뷰 쓰기" });
  await card.click();
  await expect(page.getByRole("heading", { level: 1, name: BACKPACK, exact: true })).toBeVisible();
  await page.getByRole("button", { name: "장바구니 담기" }).filter({ visible: true }).click();
  await page.getByRole("link", { name: "장바구니 보기" }).filter({ visible: true }).click();
  await expect(page.getByText("쓸 수 있는 적립금 5원")).toBeVisible();
  await expect(page.getByLabel("적립금", { exact: true })).toHaveValue("");

  const admin = await deliverAsAdmin(browser, orderId);
  await page.goto(`/orders/${orderId}`);
  await page.getByRole("button", { name: `${BACKPACK} 반품 신청` }).click();
  await page.getByLabel("반품 사유").selectOption({ label: "단순 변심" });
  await page.getByRole("button", { name: "신청하기" }).click();
  await expect(main).toContainText("환불 예정 금액");
  await admin.goto("/admin/returns");
  await admin
    .getByRole("main")
    .getByRole("listitem")
    .filter({ hasText: `주문 ${orderId},` })
    .getByRole("button", { name: "반품 완료" })
    .click();
  await expect(admin.getByRole("main")).toContainText("완료했습니다.");

  // 상품 금액 비율로 나누면 119,100 × 84,000 / 124,500 = 80,356원, 적립금은 269원입니다.
  await page.reload();
  await expect(main).toContainText("환불 금액 80,356원, 적립금 269원");
  await expect(main.getByRole("definition").filter({ hasText: "80,356원, 적립금 269원" })).toBeVisible();
  // 쌓인 1,191원 가운데 남은 결제 금액 38,744원의 몫인 387원만 남습니다.
  await expect(main).toContainText("1,191원 (반품으로 804원 취소)");

  await header(page, "적립금").click();
  // 405 - 400 + 1,191 + 269 - 804
  await expect(main.locator("strong").first()).toHaveText("661원");
  await page.goto("/grade");
  // 40,500 + 119,100 - 80,356
  await expect(main).toContainText("구매 금액 79,244원");
});

test("로그아웃하고 다른 회원이 로그인하면 앞사람의 주문이 보이지 않는다", async ({ page, browser }) => {
  const other = await browser.newPage();
  await signUp(other);
  const email = await other.evaluate(async () => (await (await fetch("/api/auth/me")).json()).email as string);
  await other.close();

  const main = page.getByRole("main");
  await signUp(page);
  await addToCart(page, TOTE);
  await placeOrder(page);
  await header(page, "주문 내역").click();
  await expect(main.getByRole("link", { name: TOTE })).toBeVisible();

  await page.getByRole("button", { name: "로그아웃" }).click();
  await expect(page).toHaveURL("/");
  await header(page, "로그인").click();
  await page.getByLabel("이메일").fill(email);
  await page.getByLabel("비밀번호").fill("test-pass-1");
  await main.getByRole("button", { name: "로그인" }).click();
  await expect(page.getByRole("button", { name: "로그아웃" })).toBeVisible();

  // 응답을 붙잡아 두고, 새 주문 내역을 받기 전 화면을 확인합니다.
  let release = () => {};
  const held = new Promise<void>((resolve) => (release = resolve));
  await page.route("**/api/orders", async (route) => {
    await held;
    await route.continue();
  });
  await header(page, "주문 내역").click();
  await expect(page.getByRole("heading", { name: "주문 내역" })).toBeVisible();
  await expect(main.getByText("불러오는 중입니다", { exact: true })).toBeVisible();
  // Next.js가 숨겨 둔 이전 화면은 빼고 봅니다.
  await expect(main.getByRole("link", { name: TOTE }).filter({ visible: true })).toHaveCount(0);
  release();
  await expect(main).toContainText("아직 주문한 상품이 없습니다.");
});

test("보던 마지막 페이지가 없어지면 남은 페이지로 옮긴다", async ({ page }) => {
  const entry = { id: 1, type: "REVIEW_REWARD", amount: 500, orderId: null, productId: 1, productOnSale: true, createdAt: "2026-01-01T00:00:00Z" };
  await page.route("**/api/points?page=*", (route) => {
    const first = route.request().url().endsWith("page=0");
    // 1페이지를 볼 때는 2페이지까지 있었지만, 넘어가 보니 없어진 상황입니다.
    const history = { items: first ? [entry] : [], page: first ? 0 : 1, totalPages: first ? 2 : 1, totalItems: 1 };
    return route.fulfill({ json: { balance: 500, rewardPercent: 1, reviewReward: 500, history } });
  });
  await signUp(page, "/points");
  await page.getByRole("button", { name: "다음" }).click();
  await expect(page.getByText("1 / 2")).toBeVisible();
  await expect(page.getByRole("list", { name: "적립금 내역" }).getByRole("listitem")).toHaveCount(1);
});

test("휴대전화에서 로그인해도 머리말이 세 줄을 넘지 않는다", async ({ page }) => {
  await page.setViewportSize({ width: 360, height: 740 });
  await signUp(page);
  await expect(header(page, "장바구니")).toBeInViewport({ ratio: 1 });
  // 한 줄은 약 40px입니다. 네 줄이 되면 190px를 넘습니다.
  expect((await page.getByRole("banner").boundingBox())?.height).toBeLessThan(170);
  await header(page, "찜").click();
  await expect(page.getByRole("heading", { level: 1, name: "찜한 상품" })).toBeVisible();
});

test("로그인 뒤 돌아갈 주소로 다른 사이트를 넣어도 우리 사이트에 남는다", async ({ page }) => {
  await signUp(page);
  const email = await page.evaluate(async () => (await (await fetch("/api/auth/me")).json()).email as string);
  for (const next of ["//evil.test/x", "/.//evil.test/x", "/a/..//evil.test/x", "/.\\\\evil.test/x"]) {
    await page.getByRole("button", { name: "로그아웃" }).click();
    await expect(page.getByRole("banner").getByRole("link", { name: "로그인" })).toBeVisible();
    await page.goto(`/login?next=${encodeURIComponent(next)}`);
    await page.getByLabel("이메일").fill(email);
    await page.getByLabel("비밀번호").fill("test-pass-1");
    await page.getByRole("main").getByRole("button", { name: "로그인" }).click();
    await expect(page.getByRole("button", { name: "로그아웃" })).toBeVisible();
    await expect(page).toHaveURL("/");
  }
});

test("장바구니에서 판매를 멈춘 상품은 링크 없이 알리고 주문하지 못하게 한다", async ({ page }) => {
  await page.route("**/api/cart", async (route) => {
    if (route.request().method() !== "GET") return route.continue();
    const response = await route.fetch();
    const lines = (await response.json()) as object[];
    await route.fulfill({ response, json: lines.map((line) => ({ ...line, stock: 0, onSale: false })) });
  });
  await signUp(page);
  await addToCart(page, TOTE);
  const row = page.getByRole("main").getByRole("listitem").filter({ hasText: TOTE, visible: true });
  await expect(row).toContainText("판매가 중지된 상품입니다.");
  await expect(row.getByRole("link")).toHaveCount(0);
  await expect(page.getByRole("button", { name: "모의 결제로 주문하기" })).toBeDisabled();
});
