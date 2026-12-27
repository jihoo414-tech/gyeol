import { randomUUID } from "node:crypto";
import { expect, test } from "@playwright/test";
import { openProduct, signInAsAdmin, signUp } from "./helpers";

/** bootTestRun이 함께 켜는 메일 서버. 메일을 밖으로 보내지 않고 받아 두기만 합니다. */
const MAILPIT = "http://localhost:8025/api/v1";

test("재입고되면 메일이 가고 관리자가 보낸 기록을 본다", async ({ page, browser, request }) => {
  const name = `메일 셔츠 ${randomUUID().slice(0, 8)}`;
  const admin = await browser.newPage();
  await signInAsAdmin(admin, "/admin/products/new");
  await admin.getByLabel("브랜드").fill("소금창고");
  await admin.getByLabel("상품 이름").fill(name);
  await admin.getByLabel("정가(원)").fill("50000");
  await admin.getByLabel("설명").fill("재입고 메일 테스트 상품입니다.");
  await admin.getByLabel("사이즈", { exact: true }).fill("M");
  await admin.getByLabel("재고", { exact: true }).fill("0");
  await admin.getByRole("button", { name: "등록하기" }).click();
  await expect(admin.getByRole("heading", { level: 1, name })).toBeVisible();

  await signUp(page);
  await openProduct(page, name);
  await page.getByRole("button", { name: "재입고 알림 신청" }).click();
  await expect(page.getByText("M 사이즈가 들어오면 알려 드리겠습니다.")).toBeVisible();

  await admin.getByLabel("M 재고 증감").fill("2");
  await admin.getByRole("button", { name: "M 재고 반영" }).click();

  const search = async () => {
    const response = await request.get(`${MAILPIT}/search`, { params: { query: `subject:"${name}"` } });
    return (await response.json()).messages as { ID: string }[];
  };
  await expect.poll(async () => (await search()).length, { timeout: 20_000 }).toBe(1);
  const mail = await (await request.get(`${MAILPIT}/message/${(await search())[0].ID}`)).json();

  // 메일의 링크를 열면 그 상품이 나옵니다.
  await page.goto(mail.Text.match(/https?:\/\/\S+/)[0]);
  await expect(page.getByRole("heading", { level: 1, name })).toBeVisible();

  await admin.goto("/admin/mails");
  await admin.getByRole("button", { name: "보냄", exact: true }).click();
  await expect(admin.getByRole("listitem").filter({ hasText: name })).toContainText(mail.To[0].Address);
  await admin.close();
});
