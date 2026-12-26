import { expect, test } from "@playwright/test";
import { addToCart, openProduct, placeOrder, signUp } from "./helpers";

test("상품을 분류와 검색으로 찾고 없는 상품은 안내한다", async ({ page }) => {
  await page.goto("/");
  await page.getByRole("navigation", { name: "상품 분류" }).getByRole("link", { name: "가방" }).click();
  await expect(page.getByRole("heading", { level: 1, name: "가방" })).toBeVisible();
  await expect(page.getByText("상품 3개").filter({ visible: true })).toBeVisible();

  await page.getByRole("searchbox", { name: "상품 검색" }).fill("백팩");
  await page.getByRole("button", { name: "검색" }).click();
  await expect(page.getByRole("heading", { level: 1, name: "‘백팩’ 검색 결과" })).toBeVisible();
  await expect(page.getByRole("main").getByRole("link", { name: "롤탑 백팩" })).toBeVisible();

  await page.goto("/products/999999");
  await expect(page.getByRole("heading", { name: "찾는 페이지가 없습니다" })).toBeVisible();
});

test("로그인하지 않고 찜하면 가입한 뒤 보던 화면으로 돌아온다", async ({ page }) => {
  await page.goto("/products?category=BAG");
  const heart = page.getByRole("button", { name: "롤탑 백팩 찜하기" });
  await heart.click();
  await expect(page).toHaveURL(/\/login\?next=/);
  await page.getByRole("main").getByRole("link", { name: "회원가입" }).click();
  await expect(page).toHaveURL(/\/signup\?next=/);
  await signUp(page);
  await expect(page).toHaveURL(/\/products\?category=BAG$/);

  await heart.click();
  await expect(heart).toHaveAttribute("aria-pressed", "true");
  await page.getByRole("link", { name: "찜 1", exact: true }).click();
  await expect(page.getByRole("heading", { name: "찜한 상품" })).toBeVisible();
  await expect(page.getByRole("main").getByRole("link", { name: "롤탑 백팩" })).toBeVisible();
});

test("쿠폰으로 할인받아 주문하고 취소하면 쿠폰이 돌아온다", async ({ page }) => {
  await signUp(page, "/coupons");
  await page.getByRole("button", { name: "겨울옷 10% 할인 받기" }).click();
  await expect(page.getByRole("button", { name: "겨울옷 10% 할인 받음" })).toBeDisabled();

  await addToCart(page, "반달 숄더백");
  const main = page.getByRole("main");
  await page.getByRole("button", { name: "반달 숄더백 수량 늘리기" }).click();
  await page.getByLabel("쿠폰").selectOption({ label: "겨울옷 10% 할인" });
  await expect(main).toContainText("−16,800원");
  await placeOrder(page);
  await expect(main).toContainText("151,200원 (모의 결제)");

  page.on("dialog", (dialog) => dialog.accept());
  await page.getByRole("button", { name: "주문 취소" }).click();
  await expect(page.getByRole("heading", { name: "취소한 주문입니다" })).toBeVisible();
  await expect(page.getByRole("button", { name: "주문 취소" })).toHaveCount(0);
  await main.getByRole("link", { name: "주문 내역 보기" }).click();
  await expect(main.getByRole("link", { name: /취소됨.*반달 숄더백/ })).toBeVisible();

  await page.goto("/coupons");
  await expect(main).toContainText("사용 가능");
});

test("구매한 상품에 리뷰를 쓰고 고치고 지운다", async ({ page }) => {
  const name = "데일리 캔버스 토트";
  await signUp(page);
  await openProduct(page, name);
  const reviews = page.getByRole("region", { name: /^리뷰/ });
  await expect(reviews).toContainText("구매한 회원만 리뷰를 쓸 수 있습니다.");

  await addToCart(page, name);
  await placeOrder(page);
  await page.getByRole("link", { name: `${name} 리뷰 쓰기` }).click();

  await reviews.getByText("4점", { exact: true }).click();
  await reviews.getByLabel("내용").fill("생각보다 튼튼해요.");
  await reviews.getByRole("button", { name: "등록하기" }).click();
  await expect(reviews.getByRole("heading", { name: "내가 쓴 리뷰" })).toBeVisible();
  await expect(reviews.getByRole("listitem").filter({ hasText: "생각보다 튼튼해요." }).first()).toContainText("김**");

  await reviews.getByRole("button", { name: "수정", exact: true }).click();
  await reviews.getByLabel("내용").fill("노트북도 들어가요.");
  await reviews.getByRole("button", { name: "수정하기" }).click();
  await expect(reviews.getByRole("listitem").first()).toContainText("노트북도 들어가요.");

  page.on("dialog", (dialog) => dialog.accept());
  await reviews.getByRole("button", { name: "삭제", exact: true }).click();
  await expect(reviews.getByRole("heading", { name: "리뷰 쓰기" })).toBeVisible();
});

test("랭킹을 분류와 기간으로 나눠 본다", async ({ page }) => {
  await page.goto("/rankings");
  await page.getByRole("navigation", { name: "랭킹 분류" }).getByRole("link", { name: "신발" }).click();
  await expect(page).toHaveURL(/category=SHOES/);
  await page.getByRole("navigation", { name: "랭킹 기간" }).getByRole("link", { name: "1일", exact: true }).click();
  await expect(page).toHaveURL(/period=DAILY&category=SHOES/);
  await expect(page.getByRole("main").getByRole("listitem")).toHaveCount(3);
});
