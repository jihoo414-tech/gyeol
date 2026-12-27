import { expect, test, type Page } from "@playwright/test";
import { addToCart, signUp } from "./helpers";

/**
 * 테스트 서버에는 토스 키가 없으므로 결제 API와 토스 SDK의 답을 흉내 내서 화면만 확인합니다.
 * 서버가 승인하고 되돌리는 것은 백엔드의 PaymentTests가 확인합니다.
 */
async function useToss(page: Page, sdk: string) {
  await page.route("**/api/payments/config", (route) => route.fulfill({ json: { clientKey: "test_ck_e2e" } }));
  await page.route("**/api/payments", (route) => route.fulfill({ status: 201, json: { orderUid: "e2e-order-uid" } }));
  await page.route("https://js.tosspayments.com/v2/standard", (route) =>
    route.fulfill({
      contentType: "text/javascript",
      body: `window.TossPayments = (key) => ({ payment: () => ({ requestPayment: async (request) => { ${sdk} } }) });`,
    }),
  );
}

const RETURN = "location.href = `${request.successUrl}?paymentKey=e2e-key&orderId=${request.orderId}&amount=${request.amount.value}`;";

async function pay(page: Page) {
  await signUp(page);
  await addToCart(page, "데일리 캔버스 토트");
  await page.getByLabel("받는 분").fill("김하나");
  await page.getByLabel("연락처").fill("010-1234-5678");
  await page.getByLabel("주소").fill("서울시 테스트로 1");
  await page.getByRole("button", { name: "원 결제하기" }).click();
}

test("결제창을 닫으면 장바구니에 남아 다시 결제할 수 있다", async ({ page }) => {
  await useToss(page, 'throw Object.assign(new Error("취소"), { code: "USER_CANCEL" });');
  await pay(page);
  await expect(page.getByText("결제를 취소했습니다. 상품은 장바구니에 그대로 있습니다.")).toBeVisible();
  await expect(page.getByRole("button", { name: "원 결제하기" })).toBeEnabled();
});

test("승인이 거절되면 이유를 보여 준다", async ({ page }) => {
  await useToss(page, RETURN);
  let sent: unknown;
  await page.route("**/api/payments/confirm", (route) => {
    sent = route.request().postDataJSON();
    return route.fulfill({ json: { status: "FAILED", orderId: 1, message: "한도초과 혹은 잔액부족으로 결제에 실패했습니다." } });
  });
  await pay(page);
  await expect(page.getByRole("heading", { name: "결제하지 못했습니다" })).toBeVisible();
  await expect(page.getByRole("main")).toContainText("한도초과");
  expect(sent).toEqual({ paymentKey: "e2e-key", orderUid: "e2e-order-uid", amount: expect.any(Number) });
  await page.getByRole("link", { name: "장바구니로 가기" }).click();
  await expect(page.getByRole("heading", { name: "장바구니" })).toBeVisible();
});

test("결과를 모르면 기다렸다가 끝난 주문을 보여 준다", async ({ page }) => {
  await useToss(page, RETURN);
  // 처음에는 서버의 답을 받지 못하고, 다시 확인하면 결제사의 답을 기다립니다.
  let confirms = 0;
  await page.route("**/api/payments/confirm", (route) =>
    ++confirms === 1 ? route.abort() : route.fulfill({ json: { status: "CONFIRMING", orderId: 1, message: null } }),
  );
  let polls = 0;
  await page.route("**/api/payments/e2e-order-uid", (route) =>
    route.fulfill({ json: { status: ++polls > 1 ? "PAID" : "CONFIRMING", orderId: 999999, message: null } }),
  );
  await pay(page);
  await expect(page.getByRole("heading", { name: "결제 결과를 확인하지 못했습니다" })).toBeVisible();
  await page.getByRole("button", { name: "다시 확인하기" }).click();
  await expect(page.getByText("결제사의 답이 늦어지고 있습니다")).toBeVisible();
  await expect(page).toHaveURL(/\/orders\/999999$/);
});

test("결제창에서 실패하면 주소에 담긴 문구는 보여 주지 않는다", async ({ page }) => {
  await page.goto("/payments/fail?code=PAY_PROCESS_ABORTED&message=아무나+쓴+글");
  await expect(page.getByText("결제하는 중에 문제가 생겼습니다. 다시 시도해 주세요.")).toBeVisible();
  await expect(page.getByText("아무나 쓴 글")).toHaveCount(0);
});
