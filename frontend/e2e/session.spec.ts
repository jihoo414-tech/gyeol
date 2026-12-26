import { randomUUID } from "node:crypto";
import { expect, test, type Page } from "@playwright/test";
import { openProduct, signUp } from "./helpers";

const PRODUCT = "라운드 토 더비";
const logout = (page: Page) => page.getByRole("button", { name: "로그아웃" });

test("찜 조회가 실패해도 로그인한 상태로 보인다", async ({ page }) => {
  await signUp(page);
  await page.route("**/api/wishes", (route) => route.fulfill({ status: 500 }));
  const failed = page.waitForResponse("**/api/wishes");
  await page.reload();
  await failed;
  await expect(logout(page)).toBeVisible();
});

test("로그아웃한 뒤 앞선 응답이 늦게 와도 로그인한 것처럼 보이지 않는다", async ({ page }) => {
  await signUp(page);
  await openProduct(page, "데일리 캔버스 토트");
  // 장바구니에 담은 뒤의 장바구니 조회를 로그아웃이 끝날 때까지 붙잡아 둡니다.
  let release = () => {};
  const held = new Promise<void>((resolve) => (release = resolve));
  let reached = () => {};
  const waiting = new Promise<void>((resolve) => (reached = resolve));
  await page.route("**/api/cart", async (route) => {
    if (route.request().method() !== "GET") return route.continue();
    const response = await route.fetch();
    reached();
    await held;
    await route.fulfill({ response });
  });
  await page.getByRole("button", { name: "장바구니 담기" }).click();
  await waiting;
  await logout(page).click();
  const login = page.getByRole("banner").getByRole("link", { name: "로그인" });
  await expect(login).toBeVisible();

  const late = page.waitForResponse("**/api/cart");
  release();
  await (await late).finished();
  // 늦은 응답이 화면에 반영될 시간을 준 다음에 봅니다.
  await page.evaluate(() => new Promise((resolve) => setTimeout(resolve, 300)));
  await expect(login).toBeVisible();
  await expect(logout(page)).toHaveCount(0);
});

test("로그인이 풀린 채 문의를 등록하면 안내하고, 다시 로그인하면 쓰던 글이 남아 있다", async ({ page, context }) => {
  const content = `발볼이 넓나요? ${randomUUID().slice(0, 8)}`;
  await signUp(page);
  const email = await page.evaluate(async () => (await (await fetch("/api/auth/me")).json()).email as string);
  await openProduct(page, PRODUCT);
  const questions = page.getByRole("region", { name: /^상품 문의/ }).filter({ visible: true });
  await questions.getByRole("button", { name: "문의하기" }).click();
  await questions.getByLabel("문의 내용").fill(content);

  await context.clearCookies();
  await questions.getByRole("button", { name: "등록하기" }).click();
  await expect(questions.getByRole("alert")).toContainText("로그인이 풀렸습니다. 다시 로그인해 주세요.");
  await expect(questions.getByLabel("문의 내용")).toHaveValue(content);

  await questions.getByRole("link", { name: "로그인하기" }).click();
  await page.getByLabel("이메일").fill(email);
  await page.getByLabel("비밀번호").fill("wrong-pass-1");
  const submit = page.getByRole("main").getByRole("button", { name: "로그인" });
  await submit.click();
  // 비밀번호가 틀린 것은 로그인이 풀렸다고 하지 않습니다.
  await expect(page.getByText("이메일 또는 비밀번호가 올바르지 않습니다.")).toBeVisible();
  await page.getByLabel("비밀번호").fill("test-pass-1");
  await submit.click();
  await expect(questions.getByLabel("문의 내용")).toHaveValue(content);
  await questions.getByRole("button", { name: "등록하기" }).click();
  await expect(questions.getByRole("listitem").filter({ hasText: content })).toBeVisible();
});

test("상품과 브랜드 화면의 탭 제목에 이름이 나온다", async ({ page }) => {
  await openProduct(page, PRODUCT);
  await expect(page).toHaveTitle(`${PRODUCT} | 결`);
  const brand = page.getByRole("main").locator('a[href^="/brands/"]').filter({ visible: true }).first();
  const name = await brand.innerText();
  await brand.click();
  await expect(page).toHaveTitle(`${name} | 결`);
});

test("없는 페이지로 들어오면 마지막 페이지로 옮긴다", async ({ page }) => {
  await page.goto("/products?category=BAG&page=40");
  await expect(page.getByRole("main").getByRole("link", { name: "롤탑 백팩" })).toBeVisible();
  await expect(page).not.toHaveURL(/page=/);
});
