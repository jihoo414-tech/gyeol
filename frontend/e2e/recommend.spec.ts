import { expect, test } from "@playwright/test";
import { openProduct, signUp } from "./helpers";

test("본 상품이 최근 순서로 쌓이고 모두 지울 수 있다", async ({ page }) => {
  await page.goto("/recent");
  await expect(page.getByText("아직 본 상품이 없습니다.")).toBeVisible();

  for (const name of ["반달 숄더백", "라운드 토 더비", "반달 숄더백"]) await openProduct(page, name);
  const cards = page.getByRole("main").getByRole("listitem").filter({ visible: true });
  await page.getByRole("link", { name: "최근 본 상품", exact: true }).click();
  await expect(page.getByRole("heading", { level: 1, name: "최근 본 상품" })).toBeVisible();
  await expect(cards).toHaveCount(2);
  await expect(cards.first()).toContainText("반달 숄더백");
  await expect(cards.last()).toContainText("라운드 토 더비");

  await page.goto("/");
  const shelf = page.getByRole("region", { name: "최근 본 상품" });
  await expect(shelf.getByRole("listitem")).toHaveCount(2);
  await shelf.getByRole("link", { name: "모두 보기" }).click();
  await page.getByRole("button", { name: "모두 지우기" }).click();
  await expect(page.getByText("아직 본 상품이 없습니다.").filter({ visible: true })).toBeVisible();
});

test("로그아웃하면 최근 본 상품이 지워진다", async ({ page }) => {
  await signUp(page);
  await openProduct(page, "반달 숄더백");
  await page.goto("/recent");
  await expect(page.getByRole("main").getByRole("link", { name: "반달 숄더백" })).toBeVisible();
  await page.getByRole("button", { name: "로그아웃" }).click();
  await expect(page.getByRole("link", { name: "로그인", exact: true })).toBeVisible();
  await page.goto("/recent");
  await expect(page.getByText("아직 본 상품이 없습니다.")).toBeVisible();
});

test("상품 상세에서 비슷한 상품으로 이어서 본다", async ({ page }) => {
  await openProduct(page, "브이넥 라이트 니트");
  const similar = page.getByRole("region", { name: "비슷한 상품" });
  // 분류가 같은 상의가 먼저 나오고, 보고 있는 상품은 나오지 않습니다.
  await expect(similar.getByRole("listitem").first()).toBeVisible();
  await expect(similar.getByRole("link", { name: "브이넥 라이트 니트" })).toHaveCount(0);
  await similar.getByRole("link", { name: "헤비 저지 스웨트셔츠" }).click();
  await expect(page.getByRole("heading", { level: 1, name: "헤비 저지 스웨트셔츠" })).toBeVisible();
});

test("최근 본 상품이 판매 중지돼도 홈에는 볼 수 있는 상품이 나온다", async ({ page, request }) => {
  const { items } = await (await request.get("/api/products?category=SHOES")).json();
  // 서버는 없는 상품과 판매를 중지한 상품을 똑같이 뺍니다.
  const ids = [999991, 999992, 999993, 999994, items[0].id];
  await page.addInitScript((seen) => localStorage.setItem("gyeol.recent", JSON.stringify(seen)), ids);
  await page.goto("/");
  await expect(page.getByRole("region", { name: "최근 본 상품" }).getByRole("listitem")).toHaveCount(1);
});

test("홈에는 최근 본 상품을 네 개까지만 보여 준다", async ({ page, request }) => {
  const { items } = await (await request.get("/api/products?size=5")).json();
  const ids: number[] = items.map((product: { id: number }) => product.id);
  await page.addInitScript((seen) => localStorage.setItem("gyeol.recent", JSON.stringify(seen)), ids);
  await page.goto("/");
  await expect(page.getByRole("region", { name: "최근 본 상품" }).getByRole("listitem")).toHaveCount(4);
});

test("홈의 추천이 본 상품과 찜에 따라 회원마다 다르다", async ({ page }) => {
  await signUp(page);
  const shelf = page.getByRole("region", { name: "김하나님을 위한 추천" });
  await expect(page.getByRole("heading", { name: "많이 팔린 옷" })).toBeVisible();
  await expect(shelf).toHaveCount(0);

  await openProduct(page, "반달 숄더백");
  await page.getByRole("banner").getByRole("link", { name: "결 홈" }).click();
  await expect(shelf).toContainText("관심 있게 보신 숄더백 위주로 골랐습니다.");
  // 같은 분류의 다른 가방이 먼저 나오고, 이미 본 상품은 맨 뒤로 갑니다.
  const cards = shelf.getByRole("listitem");
  await expect(cards).toHaveCount(3);
  await expect(cards.last()).toContainText("반달 숄더백");

  await cards.filter({ hasText: "롤탑 백팩" }).getByRole("button", { name: /찜/ }).click();
  await page.reload();
  await expect(shelf).toContainText("관심 있게 보신 백팩, 숄더백 위주로 골랐습니다.");
  await expect(cards.filter({ hasText: "롤탑 백팩" })).toHaveCount(0);

  await page.getByRole("button", { name: "로그아웃" }).click();
  await expect(page.getByRole("link", { name: "로그인", exact: true })).toBeVisible();
  await page.goto("/");
  await expect(page.getByRole("heading", { name: "많이 팔린 옷" })).toBeVisible();
  await expect(page.getByRole("region", { name: /추천/ })).toHaveCount(0);
});

test("로그인하지 않아도 본 상품으로 추천한다", async ({ page }) => {
  await openProduct(page, "라운드 토 더비");
  await page.goto("/");
  const shelf = page.getByRole("region", { name: "본 상품과 어울리는 추천" });
  await expect(shelf.getByRole("link", { name: "스웨이드 로우 스니커즈" })).toBeVisible();
  await shelf.getByRole("link", { name: "구두" }).click();
  await expect(page.getByRole("heading", { level: 1 }).filter({ visible: true })).toContainText("구두");
});
