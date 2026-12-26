import { expect, test } from "@playwright/test";

test("브랜드, 사이즈, 가격으로 상품을 좁히고 하나씩 해제한다", async ({ page }) => {
  await page.goto("/products?category=PANTS");
  const main = page.getByRole("main");
  const count = (n: number) => expect(main.getByText(`상품 ${n}개`).filter({ visible: true })).toBeVisible();
  await main.getByText("필터", { exact: true }).click();
  await main.getByRole("group", { name: "브랜드" }).getByText("북쪽마당").click();
  await main.getByRole("group", { name: "브랜드" }).getByText("모래와 실").click();
  await main.getByRole("group", { name: "사이즈" }).getByText("30", { exact: true }).click();
  await main.getByLabel("최고 가격(원)").fill("70000");
  await main.getByRole("button", { name: "필터 적용하기" }).click();

  await expect(page).toHaveURL(/category=PANTS/);
  await expect(page).toHaveURL(/maxPrice=70000/);
  await count(1);
  await expect(main.getByRole("link", { name: "와이드 턱 팬츠" })).toBeVisible();

  // 정렬을 바꿔도 필터가 남아 있어야 합니다.
  await main.getByRole("link", { name: "낮은 가격순" }).click();
  await expect(page).toHaveURL(/sort=PRICE_ASC.*brand=\d+&brand=\d+&size=30&maxPrice=70000/);

  await main.getByRole("link", { name: "70,000원 이하 해제" }).click();
  await expect(page).not.toHaveURL(/maxPrice/);
  await expect(main.getByRole("link", { name: "퍼티그 카고 팬츠" })).toBeVisible();

  await main.getByRole("link", { name: "모두 해제" }).click();
  await count(4);
  await expect(main.getByRole("list", { name: "고른 필터" })).toHaveCount(0);
});

test("브랜드 화면에서 그 브랜드 상품만 본다", async ({ page }) => {
  await page.goto("/");
  await page.getByRole("navigation", { name: "상품 분류" }).getByRole("link", { name: "브랜드" }).click();
  await page.getByRole("main").getByRole("link", { name: /^모래와 실 ?상품/ }).click();
  await expect(page.getByRole("heading", { level: 1, name: "모래와 실" })).toBeVisible();

  const main = page.getByRole("main");
  await main.getByRole("navigation", { name: "브랜드 상품 분류" }).getByRole("link", { name: "신발" }).click();
  await expect(page).toHaveURL(/category=SHOES/);
  await main.getByRole("link", { name: "스웨이드 로우 스니커즈" }).filter({ visible: true }).click();
  await expect(page.getByRole("heading", { level: 1, name: "스웨이드 로우 스니커즈" })).toBeVisible();
  await main.getByRole("link", { name: "모래와 실", exact: true }).filter({ visible: true }).click();
  await expect(page).toHaveURL(/\/brands\/\d+$/);

  await page.goto("/brands/999999");
  await expect(page.getByRole("heading", { name: "찾는 페이지가 없습니다" })).toBeVisible();
});

test("하위 분류로 좁히고 다른 하위 분류로 옮긴다", async ({ page }) => {
  await page.goto("/products?category=OUTER");
  const main = page.getByRole("main");
  const subCategories = main.getByRole("navigation", { name: "하위 분류" });
  await subCategories.getByRole("link", { name: "코트" }).click();
  await expect(page.getByRole("heading", { level: 1, name: "코트" })).toBeVisible();
  await expect(main.getByRole("link", { name: "소프트 울 하프 코트" })).toBeVisible();
  await expect(main.getByRole("link", { name: "경량 패딩 재킷" })).toHaveCount(0);

  // 필터를 적용해도 하위 분류가 남아 있어야 합니다.
  await main.getByText("필터", { exact: true }).click();
  await main.getByLabel("최저 가격(원)").fill("100000");
  await main.getByRole("button", { name: "필터 적용하기" }).click();
  await expect(page).toHaveURL(/subCategory=COAT.*minPrice=100000/);

  await subCategories.getByRole("link", { name: "패딩" }).click();
  await expect(page).toHaveURL(/subCategory=PADDING.*minPrice=100000/);
  await main.getByRole("link", { name: "경량 패딩 재킷" }).click();
  await main.getByRole("navigation", { name: "상품 위치" }).getByRole("link", { name: "패딩" }).click();
  await expect(page).toHaveURL(/category=OUTER&subCategory=PADDING$/);
});
