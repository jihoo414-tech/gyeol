import { randomUUID } from "node:crypto";
import { expect, type Browser, type Page } from "@playwright/test";

/** bootTestRun이 함께 켜는 메일 서버. 메일을 밖으로 보내지 않고 받아 두기만 합니다. */
export const MAILPIT = "http://localhost:8025/api/v1";

/** 그 이메일로 온 메일이 count통이 될 때까지 기다렸다가 가장 최근 메일의 본문을 돌려줍니다. */
export async function readMail(page: Page, email: string, count = 1) {
  const search = async () => {
    const response = await page.request.get(`${MAILPIT}/search`, { params: { query: `to:"${email}"` } });
    return (await response.json()).messages as { ID: string }[];
  };
  await expect.poll(async () => (await search()).length, { timeout: 20_000 }).toBe(count);
  const mail = await page.request.get(`${MAILPIT}/message/${(await search())[0].ID}`);
  return (await mail.json()).Text as string;
}

export const codeIn = (mail: string) => mail.match(/인증번호: (\d{6})/)![1];

/** 테스트마다 새 회원을 만들어 서로 영향을 주지 않게 합니다. */
export async function signUp(page: Page, next = "/") {
  if (!page.url().includes("/signup")) await page.goto(`/signup?next=${encodeURIComponent(next)}`);
  // Next.js는 이전 화면(로그인 폼)을 숨긴 채 남겨 두므로 보이는 칸만 고릅니다.
  const field = (label: string) => page.getByLabel(label).filter({ visible: true });
  await field("이름").fill("김하나");
  const email = `${randomUUID()}@example.com`;
  await field("이메일").fill(email);
  await field("비밀번호").fill("test-pass-1");
  await page.getByRole("button", { name: "가입하기" }).click();
  await field("인증번호").fill(codeIn(await readMail(page, email)));
  await page.getByRole("button", { name: "인증하고 가입하기" }).click();
  await expect(page.getByRole("button", { name: "로그아웃" })).toBeVisible();
  return email;
}

export async function openProduct(page: Page, name: string) {
  await page.goto(`/products?q=${encodeURIComponent(name)}`);
  await page.getByRole("main").getByRole("link", { name }).click();
  // 검색 결과 화면의 제목에도 상품 이름이 들어 있어 정확히 같은 제목을 기다립니다.
  await expect(page.getByRole("heading", { level: 1, name, exact: true })).toBeVisible();
}

/** 사이즈가 하나뿐인 상품을 장바구니에 담고 장바구니로 갑니다. */
export async function addToCart(page: Page, name: string) {
  await openProduct(page, name);
  await page.getByRole("button", { name: "장바구니 담기" }).click();
  await page.getByRole("link", { name: "장바구니 보기" }).click();
  await expect(page.getByRole("heading", { name: "장바구니" })).toBeVisible();
}

export async function placeOrder(page: Page) {
  await page.getByLabel("받는 분").fill("김하나");
  await page.getByLabel("연락처").fill("010-1234-5678");
  await page.getByLabel("주소").fill("서울시 테스트로 1");
  await page.getByRole("button", { name: "모의 결제로 주문하기" }).click();
  await expect(page.getByRole("heading", { name: "주문이 완료됐습니다" })).toBeVisible();
}

/** 임시 DB로 켠 서버(bootTestRun)에만 있는 계정입니다. */
export async function signInAsAdmin(page: Page, next: string) {
  await page.goto(`/login?next=${next}`);
  await page.getByLabel("이메일").fill("admin@example.com");
  await page.getByLabel("비밀번호").fill("admin-pass-1");
  await page.getByRole("main").getByRole("button", { name: "로그인" }).click();
  await expect(page.getByRole("link", { name: "관리", exact: true })).toBeVisible();
}

/** 주문을 배송 완료까지 넘기고, 로그인한 관리자 화면을 돌려줍니다. */
export async function deliverAsAdmin(browser: Browser, orderId?: string) {
  const admin = await browser.newPage();
  admin.on("dialog", (dialog) => dialog.accept());
  await signInAsAdmin(admin, "/admin/orders");
  const order = admin.getByRole("main").getByRole("listitem").filter({ hasText: `주문 ${orderId},` });
  for (const step of ["배송 준비 시작", "배송 시작", "배송 완료"]) {
    await order.getByRole("button", { name: step }).click();
  }
  // 누른 버튼의 글자도 "배송 완료"라서, 처리가 끝나 버튼이 없어진 것까지 확인합니다.
  await expect(order.getByRole("button")).toHaveCount(0);
  await expect(order).toContainText("배송 완료");
  return admin;
}
