import { randomUUID } from "node:crypto";
import { expect, test } from "@playwright/test";
import { codeIn, readMail, signUp } from "./helpers";

test("인증번호를 틀리면 안내하고, 이메일을 고쳐 다시 받아 가입한다", async ({ page }) => {
  const typo = `${randomUUID()}@example.com`;
  const email = `${randomUUID()}@example.com`;
  await page.goto("/signup?next=/coupons");
  await page.getByLabel("이름").fill("김하나");
  await page.getByLabel("이메일").fill(typo);
  await page.getByLabel("비밀번호").fill("test-pass-1");
  await page.getByRole("button", { name: "가입하기" }).click();
  await expect(page.getByRole("heading", { name: "이메일 인증" })).toBeVisible();

  // 돌아가도 입력한 내용이 남아 있어 이메일만 고치면 됩니다.
  await page.getByRole("button", { name: "이메일 고치기" }).click();
  await expect(page.getByLabel("이름")).toHaveValue("김하나");
  await page.getByLabel("이메일").fill(email);
  await page.getByRole("button", { name: "가입하기" }).click();

  const first = codeIn(await readMail(page, email));
  await page.getByLabel("인증번호", { exact: true }).fill(first === "000000" ? "000001" : "000000");
  await page.getByRole("button", { name: "인증하고 가입하기" }).click();
  await expect(page.getByText("인증번호가 올바르지 않습니다.")).toBeVisible();
  await page.getByRole("button", { name: "인증번호 다시 받기" }).click();
  await expect(page.getByText("인증번호를 다시 보냈습니다.")).toBeVisible();
  await page.getByLabel("인증번호", { exact: true }).fill(codeIn(await readMail(page, email, 2)));
  await page.getByRole("button", { name: "인증하고 가입하기" }).click();
  await expect(page).toHaveURL(/\/coupons$/);
  await expect(page.getByRole("button", { name: "로그아웃" })).toBeVisible();

  // 인증하고 가입한 회원에게는 인증하라는 안내가 없습니다.
  const status = page.waitForResponse("**/api/email-verification");
  await page.goto("/alerts");
  await (await status).finished();
  await expect(page.getByText("신청한 재입고 알림이 없습니다.")).toBeVisible();
  await expect(page.getByRole("region", { name: "이메일 인증" })).toHaveCount(0);
});

test("비밀번호를 잊으면 메일의 링크로 새로 정하고 로그인한다", async ({ page }) => {
  const email = await signUp(page);
  await page.getByRole("button", { name: "로그아웃" }).click();
  await page.getByRole("banner").getByRole("link", { name: "로그인" }).click();
  await page.getByRole("link", { name: "비밀번호를 잊으셨나요?" }).click();
  // 로그인 화면에도 이메일 칸이 있어, 화면이 바뀐 뒤에 채웁니다.
  await expect(page.getByRole("heading", { name: "비밀번호 찾기" })).toBeVisible();
  await page.getByLabel("이메일").filter({ visible: true }).fill(email);
  await page.getByRole("button", { name: "링크 받기" }).click();
  await expect(page.getByText(`${email} 주소로 가입했다면`)).toBeVisible();

  const link = (await readMail(page, email, 2)).match(/https?:\/\/\S+/)![0];
  await page.goto(link);
  await page.getByLabel("새 비밀번호").fill("new-pass-1");
  await page.getByRole("button", { name: "비밀번호 바꾸기" }).click();
  await expect(page.getByText("모든 기기에서 로그아웃했습니다.")).toBeVisible();

  await page.getByRole("link", { name: "새 비밀번호로 로그인" }).click();
  await page.getByLabel("이메일").filter({ visible: true }).fill(email);
  await page.getByLabel("비밀번호", { exact: true }).filter({ visible: true }).fill("new-pass-1");
  await page.getByRole("main").getByRole("button", { name: "로그인" }).click();
  await expect(page.getByRole("button", { name: "로그아웃" })).toBeVisible();

  // 이미 쓴 링크는 다시 쓸 수 없습니다.
  await page.goto(link);
  await page.getByLabel("새 비밀번호").fill("other-pass-1");
  await page.getByRole("button", { name: "비밀번호 바꾸기" }).click();
  await expect(page.getByText("쓸 수 없는 링크입니다.")).toBeVisible();
});
