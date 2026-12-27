import { randomUUID } from "node:crypto";
import { expect, test, type Page } from "@playwright/test";
import { placeOrder, signInAsAdmin, signUp } from "./helpers";

/** 정원이 찰 만큼 회원을 만들 수는 없어, 앞사람이 있을 때의 응답만 바꿔 넣고 입장은 실제 서버로 확인합니다. */
async function fakeWaiting(page: Page) {
  const state = { ahead: 1234, admit: false };
  const waiting = () => ({
    json: { status: "WAITING", ticket: "test-ticket", ahead: state.ahead, expiresAt: null, pollAfterMs: 200 },
  });
  await page.route(/\/api\/queue\/\d+$/, async (route) => {
    if (route.request().method() === "DELETE") return route.fulfill({ status: 204 });
    if (state.admit) return route.continue();
    await route.fulfill(waiting());
  });
  await page.route("**/api/queue/*/tickets/*", async (route) => {
    if (!state.admit) return route.fulfill(waiting());
    // 실제로 줄을 서고 그 응답을 돌려줍니다.
    const productUrl = route.request().url().replace(/\/tickets\/.*/, "");
    const token = (await page.context().cookies()).find((c) => c.name === "XSRF-TOKEN")!.value;
    const joined = await page.request.post(productUrl, { headers: { "X-XSRF-TOKEN": decodeURIComponent(token) } });
    await route.fulfill({ json: await joined.json() });
  });
  return state;
}

test("앞사람이 많으면 순서를 기다렸다가 차례가 되면 담고 주문한다", async ({ page, browser }) => {
  const name = `대기 셔츠 ${randomUUID().slice(0, 8)}`;
  const admin = await browser.newPage();
  await signInAsAdmin(admin, "/admin/products/new");
  await admin.goto("/admin/products/new");
  await admin.getByLabel("브랜드").fill("소금창고");
  await admin.getByLabel("상품 이름").fill(name);
  await admin.getByLabel("정가(원)").fill("50000");
  await admin.getByLabel("설명").fill("대기열 테스트 상품입니다.");
  await admin.getByLabel("사이즈", { exact: true }).fill("M");
  await admin.getByLabel("재고", { exact: true }).fill("9");
  await admin.getByLabel("한정 발매로 등록").check();
  await admin.getByLabel("발매 시각(한국 시간)").fill("2020-01-01T12:00");
  await admin.getByLabel("1인당 구매 수량(개)").fill("2");
  await admin.getByRole("button", { name: "등록하기" }).click();
  await expect(admin.getByRole("heading", { level: 1, name })).toBeVisible();
  const shopUrl = `/products/${admin.url().split("/").pop()}`;
  await admin.close();

  await signUp(page);
  const queue = await fakeWaiting(page);
  await page.goto(shopUrl);
  await page.getByRole("button", { name: "장바구니 담기" }).click();
  await expect(page.getByText("내 앞에 1,234명이 있습니다")).toBeVisible();
  await expect(page.getByRole("button", { name: "순서를 기다리는 중" })).toBeDisabled();
  queue.ahead = 7;
  await expect(page.getByText("내 앞에 7명이 있습니다")).toBeVisible();

  await page.getByRole("button", { name: "줄에서 나가기" }).click();
  await expect(page.getByText("명이 있습니다")).toBeHidden();
  await page.getByRole("button", { name: "장바구니 담기" }).click();
  await expect(page.getByText("내 앞에 7명이 있습니다")).toBeVisible();
  queue.admit = true;
  await expect(page.getByText(/장바구니에 담았습니다\. (오전|오후) \d+:\d+까지 주문해 주세요/)).toBeVisible();

  // 담은 뒤 구매 시간이 지났다면 주문할 때 다시 기다립니다.
  await page.getByRole("link", { name: "장바구니 보기" }).click();
  queue.admit = false;
  await page.getByLabel("받는 분").fill("김하나");
  await page.getByLabel("연락처").fill("010-1234-5678");
  await page.getByLabel("주소").fill("서울시 테스트로 1");
  await page.getByRole("button", { name: "모의 결제로 주문하기" }).click();
  const waiting = page.getByText("내 앞에 7명이 있습니다").filter({ visible: true });
  await expect(waiting).toBeVisible();
  await page.getByRole("button", { name: "줄에서 나가기" }).filter({ visible: true }).click();
  await expect(waiting).toBeHidden();
  queue.admit = true;
  await placeOrder(page);
});
