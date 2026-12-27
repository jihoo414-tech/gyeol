import { randomUUID } from "node:crypto";
import { expect, test, type Page } from "@playwright/test";
import { openProduct, signInAsAdmin, signUp } from "./helpers";

/** 상품 화면에서 시작해 스냅을 올리고, 스냅 화면까지 갑니다. */
async function uploadSnap(page: Page, productName: string, content: string) {
  await openProduct(page, productName);
  await page.getByRole("region", { name: /^이 상품의 스냅/ }).getByRole("link", { name: "스냅 올리기" }).click();
  await expect(page.getByRole("list", { name: "고른 상품" })).toContainText(productName);
  await page.getByLabel("코디 사진").setInputFiles({
    name: "a.png",
    mimeType: "image/png",
    buffer: await page.screenshot(),
  });
  await page.getByLabel("내용 (선택)").fill(content);
  await page.getByRole("button", { name: "올리기", exact: true }).click();
  await expect(page.getByRole("heading", { level: 1, name: "김**의 코디" })).toBeVisible();
}

test("상품을 연결해 스냅을 올리고 사진 속 상품으로 간다", async ({ page, browser }) => {
  const content = `가을 코디 ${randomUUID().slice(0, 8)}`;
  await page.goto("/snaps/new");
  await page.getByRole("main").getByRole("link", { name: "로그인" }).click();
  await page.getByRole("link", { name: "회원가입" }).click();
  await expect(page.getByRole("heading", { name: "회원가입" })).toBeVisible();
  await signUp(page);
  await expect(page.getByRole("heading", { level: 1, name: "스냅 올리기" })).toBeVisible();

  const photo = page.getByLabel("코디 사진");
  await photo.setInputFiles({ name: "memo.txt", mimeType: "text/plain", buffer: Buffer.from("글") });
  await page.getByRole("button", { name: "올리기", exact: true }).click();
  await expect(page.getByRole("main").getByRole("alert")).toContainText("사진 속 상품을 하나 이상 골라 주세요.");
  for (const name of ["롤탑 백팩", "퍼티그 카고 팬츠"]) {
    await page.getByLabel("연결할 상품 찾기").fill(name);
    await page.getByLabel("연결할 상품 찾기").press("Enter");
    await page.getByRole("button", { name: `${name} 고르기` }).click();
  }
  await page.getByRole("button", { name: "올리기", exact: true }).click();
  await expect(page.getByRole("main").getByRole("alert")).toContainText("memo.txt 파일을 사진으로 열 수 없습니다.");
  await photo.setInputFiles({ name: "a.png", mimeType: "image/png", buffer: await page.screenshot() });
  await page.getByLabel("내용 (선택)").fill(content);
  await page.getByRole("button", { name: "올리기", exact: true }).click();

  await expect(page.getByText(content).filter({ visible: true })).toBeVisible();
  await expect
    .poll(() => page.getByRole("img", { name: "김**의 코디" }).first().evaluate((e: HTMLImageElement) => e.naturalWidth))
    .toBeGreaterThan(0);
  const url = page.url();

  // 다른 사람은 로그인하지 않아도 보고, 좋아요를 누르면 로그인하러 갑니다.
  const visitor = await browser.newPage();
  await visitor.goto(url);
  await expect(visitor.getByText(content)).toBeVisible();
  await expect(visitor.getByRole("button", { name: "삭제" })).toHaveCount(0);
  await visitor.getByRole("button", { name: /^좋아요/ }).click();
  await expect(visitor).toHaveURL(/\/login\?next=%2Fsnaps%2F/);
  await visitor.close();

  const products = page.getByRole("region", { name: "사진 속 상품" });
  await expect(products.getByRole("listitem")).toHaveCount(2);
  await products.getByRole("link", { name: "롤탑 백팩" }).click();
  await expect(page.getByRole("heading", { level: 1, name: "롤탑 백팩", exact: true })).toBeVisible();
  const snapId = url.split("/").at(-1);
  await expect(
    page.getByRole("region", { name: /^이 상품의 스냅/ }).locator(`a[href="/snaps/${snapId}"]`),
  ).toBeVisible();

  // 올린 뒤 다시 열면 양식이 비어 있습니다.
  await page.getByRole("link", { name: "스냅", exact: true }).filter({ visible: true }).first().click();
  await expect(page.getByRole("heading", { level: 1, name: "스냅", exact: true })).toBeVisible();
  await page.getByRole("link", { name: "스냅 올리기" }).filter({ visible: true }).click();
  await expect(page.getByText("사진 속 상품 (0/10)").filter({ visible: true })).toBeVisible();
  await expect(page.getByLabel("연결할 상품 찾기").filter({ visible: true })).toHaveValue("");
  await expect(page.getByRole("list", { name: "찾은 상품" }).filter({ visible: true })).toHaveCount(0);
});

test("좋아요를 누르고 취소하고, 올린 사람이 지운다", async ({ page }) => {
  await signUp(page);
  await uploadSnap(page, "반달 숄더백", "봄 코디");
  const like = page.getByRole("button", { name: /^좋아요/ });
  await like.click();
  await expect(like).toHaveText("좋아요 1");
  await expect(like).toHaveAttribute("aria-pressed", "true");
  await like.click();
  await expect(like).toHaveText("좋아요 0");

  // Next.js가 줄여서 보관한 사진도 스냅과 함께 열리지 않아야 합니다.
  const photo = page.getByRole("img", { name: "김**의 코디" }).filter({ visible: true }).first();
  await expect.poll(() => photo.evaluate((e: HTMLImageElement) => e.naturalWidth)).toBeGreaterThan(0);
  const photoUrl = await photo.evaluate((e: HTMLImageElement) => e.currentSrc);
  expect(photoUrl).toContain("/_next/image");
  expect((await page.request.get(photoUrl)).status()).toBe(200);

  page.on("dialog", (dialog) => dialog.accept());
  await page.getByRole("button", { name: "삭제", exact: true }).click();
  await expect(page.getByRole("heading", { level: 1, name: "내 스냅" })).toBeVisible();
  expect((await page.request.get(photoUrl)).status()).toBe(404);
  await expect(page.getByText("아직 올린 스냅이 없습니다.")).toBeVisible();
});

test("신고된 스냅을 관리자가 숨기면 올린 사람만 본다", async ({ page, browser }) => {
  const content = `신고 확인 ${randomUUID().slice(0, 8)}`;
  await signUp(page);
  await uploadSnap(page, "반달 숄더백", content);
  const url = page.url();

  const reporter = await browser.newPage();
  await signUp(reporter, new URL(url).pathname);
  await reporter.getByRole("button", { name: "신고하기" }).click();
  await reporter.getByLabel("다른 사람의 사진을 가져옴").check();
  await reporter.getByRole("button", { name: "신고 보내기" }).click();
  await expect(reporter.getByText("신고한 스냅입니다.")).toBeVisible();

  const admin = await browser.newPage();
  await signInAsAdmin(admin, "/admin/snaps");
  const row = admin.getByRole("main").getByRole("listitem").filter({ hasText: content });
  await expect(row).toContainText("다른 사람의 사진을 가져옴");
  await row.getByRole("button", { name: "숨기기" }).click();
  await expect(row).toHaveCount(0);

  await reporter.reload();
  await expect(reporter.getByText("스냅을 찾을 수 없습니다.")).toBeVisible();
  await reporter.close();
  await page.reload();
  await expect(page.getByText("관리자가 숨긴 스냅입니다.")).toBeVisible();

  await admin.getByRole("button", { name: "숨김", exact: true }).click();
  await row.getByRole("button", { name: "다시 보이기" }).click();
  await expect(row).toHaveCount(0);
  await admin.close();
  const visitor = await browser.newPage();
  await visitor.goto(url);
  await expect(visitor.getByText(content)).toBeVisible();
  await visitor.close();
});

test("휴대전화에서 스냅에 연결할 상품을 골라도 화면이 옆으로 밀리지 않는다", async ({ page }) => {
  await page.setViewportSize({ width: 360, height: 740 });
  await signUp(page, "/snaps/new?productId=1");
  await page.getByLabel("연결할 상품 찾기").fill("백팩");
  await page.getByRole("button", { name: "찾기" }).click();
  await expect(page.getByRole("list", { name: "찾은 상품" })).toBeVisible();
  expect(await page.evaluate(() => document.documentElement.scrollWidth)).toBe(360);
});
