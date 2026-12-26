import { randomUUID } from "node:crypto";
import { expect, test, type Locator, type Page } from "@playwright/test";
import { addToCart, openProduct, placeOrder, signUp } from "./helpers";

/** 임시 DB로 켠 서버(bootTestRun)에만 있는 계정입니다. */
async function signInAsAdmin(page: Page, next: string) {
  await page.goto(`/login?next=${next}`);
  await page.getByLabel("이메일").fill("admin@example.com");
  await page.getByLabel("비밀번호").fill("admin-pass-1");
  await page.getByRole("main").getByRole("button", { name: "로그인" }).click();
  await expect(page.getByRole("link", { name: "관리", exact: true })).toBeVisible();
}

test("일반 회원은 관리 화면을 볼 수 없다", async ({ page }) => {
  await signUp(page);
  await expect(page.getByRole("link", { name: "관리", exact: true })).toHaveCount(0);
  await page.goto("/admin/products");
  await expect(page.getByText("관리자만 볼 수 있는 화면입니다.")).toBeVisible();
});

test("관리자가 상품을 등록하고 재고와 가격을 바꾸고 판매를 멈춘다", async ({ page }) => {
  const name = `테스트 셔츠 ${randomUUID().slice(0, 8)}`;
  await signInAsAdmin(page, "/admin/products");
  await page.getByRole("link", { name: "상품 등록" }).click();
  await page.getByLabel("브랜드").fill("소금창고");
  await page.getByLabel("상품 이름").fill(name);
  await page.getByLabel("정가(원)").fill("50000");
  await page.getByLabel("설명").fill("테스트로 만든 상품입니다.");
  await page.getByLabel("사이즈", { exact: true }).fill("M");
  await page.getByLabel("재고", { exact: true }).fill("3");
  await page.getByRole("button", { name: "등록하기" }).click();
  await expect(page.getByRole("heading", { level: 1, name })).toBeVisible();

  const main = page.getByRole("main");
  await page.getByLabel("M 재고 증감").fill("5");
  await page.getByRole("button", { name: "M 재고 반영" }).click();
  await expect(main.getByRole("listitem").filter({ hasText: "8개" })).toBeVisible();

  await page.getByLabel("할인율(%)").filter({ visible: true }).fill("20");
  await page.getByRole("button", { name: "저장하기" }).click();
  await expect(main).toContainText("저장했습니다.");

  await page.getByRole("link", { name: "상점에서 보기" }).click();
  // 숨겨진 이전 화면에도 같은 글자가 있을 수 있어, 상점 화면에만 있는 버튼으로 이동을 확인합니다.
  await expect(page.getByRole("button", { name: "장바구니 담기" })).toBeVisible();
  await expect(main.getByText("40,000원").filter({ visible: true })).toBeVisible();
  const shopUrl = page.url();

  await page.goBack();
  await page.getByRole("button", { name: "판매 중지하기" }).click();
  await expect(page.getByRole("button", { name: "다시 판매하기" })).toBeVisible();
  await page.goto(shopUrl);
  await expect(page.getByRole("heading", { name: "찾는 페이지가 없습니다" })).toBeVisible();
});

test("관리자가 쿠폰을 발행하고 발급을 멈춘다", async ({ page }) => {
  const name = `테스트 쿠폰 ${randomUUID().slice(0, 8)}`;
  await signInAsAdmin(page, "/admin/coupons");
  await page.getByLabel("쿠폰 이름").fill(name);
  await page.getByLabel("할인 방식").selectOption("PERCENT");
  await page.getByLabel("할인율(%)").fill("15");
  await page.getByLabel("수량(장)").fill("10");
  await page.getByLabel("만료 시각(한국 시간)").fill("2099-12-31T23:59");
  await page.getByRole("button", { name: "발행하기" }).click();
  const row = page.getByRole("main").getByRole("listitem").filter({ hasText: name });
  await expect(row).toContainText("0 / 10장 발급");
  await expect(row).toContainText("2099년 12월 31일");

  page.on("dialog", (dialog) => dialog.accept());
  await row.getByRole("button", { name: `${name} 발급 중지` }).click();
  await expect(row).toContainText("발급 종료");
  await page.goto("/coupons");
  await expect(page.getByRole("button", { name: `${name} 소진` })).toBeDisabled();
});

test("관리자가 배송을 시작하면 고객은 취소할 수 없다", async ({ page, browser }) => {
  await signUp(page);
  await addToCart(page, "롤탑 백팩");
  await placeOrder(page);
  const orderId = page.url().split("/").pop();
  const steps = page.getByRole("list", { name: "배송 단계" });
  await expect(steps.locator("[aria-current=step]")).toHaveText("결제 완료");
  await expect(page.getByRole("button", { name: "주문 취소" })).toBeVisible();

  const admin = await browser.newPage();
  await signInAsAdmin(admin, "/admin/orders");
  const row = admin.getByRole("main").getByRole("listitem").filter({ hasText: `주문 ${orderId},` });
  await row.getByRole("button", { name: "배송 준비 시작" }).click();
  await row.getByRole("button", { name: "배송 시작" }).click();
  await expect(row).toContainText("배송 중");

  // 고객 화면은 아직 옛 상태입니다. 취소를 눌러도 서버가 막고 새 상태를 보여 줍니다.
  page.on("dialog", (dialog) => dialog.accept());
  await page.getByRole("button", { name: "주문 취소" }).click();
  await expect(page.getByText("배송을 시작한 주문은 취소할 수 없습니다.")).toBeVisible();
  await expect(page.getByRole("heading", { name: "배송 중입니다" })).toBeVisible();
  await expect(page.getByRole("button", { name: "주문 취소" })).toHaveCount(0);

  await row.getByRole("button", { name: "배송 완료" }).click();
  await expect(row).toContainText("배송 완료");
  await admin.close();
});

test("관리자가 올린 사진이 상점과 주문 내역에 보인다", async ({ page }) => {
  const name = `사진 상품 ${randomUUID().slice(0, 8)}`;
  const main = page.getByRole("main");
  /** 화면을 찍은 PNG를 상품 사진으로 씁니다. */
  const photo = async (fileName: string) => ({
    name: fileName,
    mimeType: "image/png",
    buffer: await page.screenshot(),
  });
  /** 주소만 있고 깨진 사진이 아닌지 실제로 그려진 크기로 확인합니다. */
  const expectDrawn = (image: Locator) =>
    expect.poll(() => image.evaluate((element: HTMLImageElement) => element.naturalWidth)).toBeGreaterThan(0);

  await signInAsAdmin(page, "/admin/products/new");
  await page.getByLabel("브랜드").fill("소금창고");
  await page.getByLabel("상품 이름").fill(name);
  await page.getByLabel("정가(원)").fill("50000");
  await page.getByLabel("설명").fill("사진 테스트 상품입니다.");
  await page.getByLabel("사이즈", { exact: true }).fill("M");
  await page.getByLabel("재고", { exact: true }).fill("3");
  await page.getByRole("button", { name: "등록하기" }).click();

  const photos = page.getByRole("region", { name: "사진" });
  const input = photos.getByLabel(/^사진 추가/);
  await input.setInputFiles([await photo("a.png"), await photo("b.png")]);
  await expect(photos).toContainText("사진 2장을 올렸습니다.");
  await expectDrawn(photos.getByRole("img", { name: "상품 사진 1" }));
  const second = await photos.getByRole("img", { name: "상품 사진 2" }).getAttribute("src");
  await photos.getByRole("button", { name: "사진 2 대표로 지정" }).click();
  await expect(photos.getByRole("img", { name: "상품 사진 1" })).toHaveAttribute("src", second!);

  await input.setInputFiles({ name: "memo.txt", mimeType: "text/plain", buffer: Buffer.from("사진 아님") });
  await expect(photos).toContainText("memo.txt 파일을 사진으로 열 수 없습니다.");
  page.on("dialog", (dialog) => dialog.accept());
  await photos.getByRole("button", { name: "사진 2 삭제" }).click();
  await expect(photos.getByRole("listitem")).toHaveCount(1);

  await page.goto(`/products?q=${encodeURIComponent(name)}`);
  await expectDrawn(main.getByRole("link", { name }).locator("img"));
  await openProduct(page, name);
  await expectDrawn(main.getByRole("img", { name: `${name} 사진 1` }));
  await addToCart(page, name);
  await expectDrawn(main.locator("li img").filter({ visible: true }));
  await placeOrder(page);
  await expectDrawn(main.locator("li img").filter({ visible: true }));
});

test("배송이 끝난 상품을 반품하면 거절 사유와 완료 상태가 보인다", async ({ page, browser }) => {
  const name = "데일리 캔버스 토트";
  await signUp(page);
  await addToCart(page, name);
  await placeOrder(page);
  const orderId = page.url().split("/").pop();
  const requestButton = page.getByRole("button", { name: `${name} 반품 신청` });
  await expect(requestButton).toHaveCount(0);

  const admin = await browser.newPage();
  admin.on("dialog", (dialog) => dialog.accept());
  await signInAsAdmin(admin, "/admin/orders");
  const order = admin.getByRole("main").getByRole("listitem").filter({ hasText: `주문 ${orderId},` });
  for (const step of ["배송 준비 시작", "배송 시작", "배송 완료"]) {
    await order.getByRole("button", { name: step }).click();
  }
  await expect(order).toContainText("배송 완료");

  async function requestReturn(reason: string) {
    await page.reload();
    await requestButton.click();
    await page.getByLabel("반품 사유").selectOption({ label: reason });
    await page.getByRole("button", { name: "신청하기" }).click();
  }
  const history = page.getByRole("list", { name: `${name} 반품 내역` }).getByRole("listitem");
  const row = admin.getByRole("main").getByRole("listitem").filter({ hasText: `주문 ${orderId},` });

  await requestReturn("단순 변심");
  await expect(history).toContainText("반품 신청됨");
  await expect(requestButton).toHaveCount(0);
  await admin.goto("/admin/returns");
  await row.getByRole("button", { name: "거절", exact: true }).click();
  await row.getByLabel("거절 사유").fill("사용한 흔적이 있습니다.");
  await row.getByRole("button", { name: "거절하기" }).click();
  await expect(row).toHaveCount(0);

  await requestReturn("상품 불량");
  await expect(history.first()).toContainText("거절 사유: 사용한 흔적이 있습니다.");
  await expect(history.last()).toContainText("반품 신청됨");
  await admin.reload();
  await row.getByRole("button", { name: "반품 완료" }).click();
  await expect(admin.getByRole("status").filter({ hasText: "완료했습니다" })).toBeVisible();
  await admin.close();

  await page.reload();
  await expect(history.last()).toContainText("환불 금액");
  await page.getByRole("link", { name: "주문 내역 보기" }).click();
  await expect(page.getByRole("main").getByRole("link", { name: /배송 완료, 반품 완료/ })).toBeVisible();
});

test("구매 금액이 쌓이면 등급이 올라 등급 쿠폰을 받는다", async ({ page, browser }) => {
  const coupon = `실버 쿠폰 ${randomUUID().slice(0, 8)}`;
  const admin = await browser.newPage();
  await signInAsAdmin(admin, "/admin/coupons");
  await admin.getByLabel("쿠폰 이름").fill(coupon);
  await admin.getByLabel("할인 금액(원)").fill("1000");
  await admin.getByLabel("수량(장)").fill("10");
  await admin.getByLabel("받을 수 있는 회원").selectOption({ label: "실버 등급부터" });
  await admin.getByLabel("만료 시각(한국 시간)").fill("2099-12-31T23:59");
  await admin.getByRole("button", { name: "발행하기" }).click();
  await expect(admin.getByRole("listitem").filter({ hasText: coupon })).toContainText("실버 등급부터 받을 수 있음");

  await signUp(page, "/grade");
  const mine = page.getByRole("region", { name: "내 등급" });
  await expect(mine).toContainText("브론즈");
  await expect(mine).toContainText("200,000원 더 구매하면 실버 등급이 됩니다.");
  await page.getByRole("link", { name: "등급 쿠폰 보러 가기" }).click();
  await expect(page.getByRole("button", { name: `${coupon} 등급 부족` })).toBeDisabled();

  await openProduct(page, "소프트 울 하프 코트");
  await page.getByRole("radio", { name: /^S/ }).check({ force: true });
  await page.getByRole("button", { name: "장바구니 담기" }).click();
  await page.getByRole("link", { name: "장바구니 보기" }).click();
  await placeOrder(page);
  const orderId = page.url().split("/").pop();
  await admin.goto("/admin/orders");
  const row = admin.getByRole("main").getByRole("listitem").filter({ hasText: `주문 ${orderId},` });
  for (const step of ["배송 준비 시작", "배송 시작", "배송 완료"]) {
    await row.getByRole("button", { name: step }).click();
  }
  await expect(row).toContainText("배송 완료");
  await admin.close();

  await page.goto("/grade");
  await expect(mine).toContainText("실버");
  await expect(mine).toContainText("260,100원");
  await page.goto("/coupons");
  await page.getByRole("button", { name: `${coupon} 받기` }).click();
  await expect(page.getByRole("button", { name: `${coupon} 받음` })).toBeVisible();
});
