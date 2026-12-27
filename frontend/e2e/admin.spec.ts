import { randomUUID } from "node:crypto";
import { expect, test, type Locator } from "@playwright/test";
import { addToCart, deliverAsAdmin, openProduct, placeOrder, signInAsAdmin, signUp } from "./helpers";

test("일반 회원은 관리 화면을 볼 수 없다", async ({ page }) => {
  await signUp(page);
  await expect(page.getByRole("link", { name: "관리", exact: true })).toHaveCount(0);
  await page.goto("/admin/products");
  await expect(page.getByText("관리자만 볼 수 있는 화면입니다.")).toBeVisible();
});

test("관리자가 상품을 등록하고 재고와 가격을 바꾸고 판매를 멈춘다", async ({ page, browser }) => {
  const name = `테스트 셔츠 ${randomUUID().slice(0, 8)}`;
  await signInAsAdmin(page, "/admin/products");
  await page.getByRole("link", { name: "상품 등록" }).click();
  await page.getByLabel("브랜드").fill("소금창고");
  await page.getByLabel("상품 이름").fill(name);
  await page.locator("select[name=subCategory]").selectOption({ label: "셔츠" });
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

  await page.getByLabel("할인율(%)", { exact: true }).filter({ visible: true }).fill("20");
  await page.getByRole("button", { name: "저장하기" }).click();
  await expect(main).toContainText("저장했습니다.");

  await page.getByRole("link", { name: "상점에서 보기" }).click();
  // 숨겨진 이전 화면에도 같은 글자가 있을 수 있어, 상점 화면에만 있는 버튼으로 이동을 확인합니다.
  await expect(page.getByRole("button", { name: "장바구니 담기" })).toBeVisible();
  await expect(main.getByRole("navigation", { name: "상품 위치" })).toContainText("셔츠");
  await expect(main.getByText("40,000원").filter({ visible: true })).toBeVisible();
  const shopUrl = page.url();

  // 판매를 멈추면 상품 화면이 없어지므로, 산 사람의 주문에서도 리뷰 링크를 뺍니다.
  const buyer = await browser.newPage();
  await signUp(buyer);
  await addToCart(buyer, name);
  await placeOrder(buyer);
  await expect(buyer.getByRole("link", { name: `${name} 리뷰 쓰기` })).toBeVisible();

  await page.goBack();
  await page.getByRole("button", { name: "판매 중지하기" }).click();
  await expect(page.getByRole("button", { name: "다시 판매하기" })).toBeVisible();
  await page.goto(shopUrl);
  await expect(page.getByRole("heading", { name: "찾는 페이지가 없습니다" })).toBeVisible();
  await buyer.reload();
  await expect(buyer.getByText("판매를 멈춘 상품이라 리뷰를 쓸 수 없습니다.")).toBeVisible();
  await expect(buyer.getByRole("link", { name: `${name} 리뷰 쓰기` })).toHaveCount(0);
  await buyer.close();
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
  await expect(row.getByRole("button")).toHaveCount(0);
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

  const admin = await deliverAsAdmin(browser, orderId);

  async function requestReturn(reason: string) {
    await page.reload();
    await requestButton.click();
    await page.getByLabel("반품 사유").selectOption({ label: reason });
    await page.getByRole("button", { name: "신청하기" }).click();
  }
  const history = page.getByRole("list", { name: `${name} 반품, 교환 내역` }).getByRole("listitem");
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

test("배송이 끝난 상품을 다른 사이즈로 교환한다", async ({ page, browser }) => {
  const name = "물결 조직 풀오버";
  await signUp(page);
  await openProduct(page, name);
  await page.getByText("M", { exact: true }).filter({ visible: true }).click();
  await page.getByRole("button", { name: "장바구니 담기" }).click();
  await page.getByRole("link", { name: "장바구니 보기" }).click();
  await placeOrder(page);
  const orderId = page.url().split("/").pop();
  const admin = await deliverAsAdmin(browser, orderId);

  await page.reload();
  await page.getByRole("button", { name: `${name} 교환 신청` }).click();
  const size = page.getByLabel("바꿀 사이즈");
  await expect(size.getByRole("option", { name: /^M / })).toHaveCount(0);
  await expect(size.getByRole("option", { name: "XL (품절)" })).toHaveAttribute("disabled");
  await size.selectOption("L");
  await page.getByLabel("교환 사유").selectOption({ label: "사이즈가 맞지 않음" });
  await page.getByRole("button", { name: "신청하기" }).click();
  const history = page.getByRole("list", { name: `${name} 반품, 교환 내역` }).getByRole("listitem");
  await expect(history).toContainText("교환 신청됨");
  await expect(history).toContainText("M → L");
  await expect(history).not.toContainText("환불");

  await admin.goto("/admin/returns");
  const row = admin.getByRole("main").getByRole("listitem").filter({ hasText: `주문 ${orderId},` });
  await expect(row).toContainText("(M → L, 1개)");
  await row.getByRole("button", { name: "교환 완료" }).click();
  await expect(admin.getByRole("status").filter({ hasText: "완료했습니다" })).toBeVisible();
  await admin.close();

  await page.getByRole("link", { name: "주문 내역 보기" }).click();
  await expect(page.getByRole("main").getByRole("link", { name: /배송 완료, 교환 완료/ })).toBeVisible();
});

test("띄어쓰기 없는 긴 이름의 상품이 있어도 휴대전화 화면이 옆으로 밀리지 않는다", async ({ page }) => {
  const word = `띄어쓰기없이계속이어지는아주긴이름${randomUUID().slice(0, 8)}`;
  await signInAsAdmin(page, "/admin/products/new");
  await page.getByLabel("브랜드", { exact: true }).fill(word);
  await page.getByLabel("상품 이름").fill(word + word);
  await page.getByLabel("정가(원)").fill("30000");
  await page.getByLabel("설명").fill(word + word);
  await page.getByLabel("사이즈", { exact: true }).fill("FREE");
  await page.getByLabel("재고", { exact: true }).fill("1");
  await page.getByRole("button", { name: "등록하기" }).click();
  await expect(page.getByRole("heading", { level: 1, name: word })).toBeVisible();
  const id = page.url().split("/").pop();

  await page.setViewportSize({ width: 360, height: 740 });
  for (const path of [`/admin/products/${id}`, `/products/${id}`, `/products?q=${encodeURIComponent(word)}`, "/brands"]) {
    await page.goto(path);
    await expect(page.getByRole("main").getByText(word).first()).toBeVisible();
    expect(await page.evaluate(() => document.documentElement.scrollWidth), path).toBe(360);
  }
});
