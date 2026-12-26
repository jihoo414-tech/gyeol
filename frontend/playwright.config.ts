import { defineConfig, devices } from "@playwright/test";

const gradlew = process.platform === "win32" ? ".\\gradlew.bat" : "./gradlew";
const reuseExistingServer = !process.env.CI;

/** 실제 백엔드와 임시 MySQL을 함께 띄웁니다. 이미 켜 둔 서버가 있으면 그대로 씁니다. */
export default defineConfig({
  testDir: "e2e",
  fullyParallel: true,
  forbidOnly: !!process.env.CI,
  reporter: process.env.CI ? [["github"], ["html", { open: "never" }]] : "list",
  use: {
    baseURL: "http://localhost:3000",
    locale: "ko-KR",
    trace: "retain-on-failure",
  },
  projects: [{ name: "chromium", use: devices["Desktop Chrome"] }],
  webServer: [
    {
      command: `${gradlew} bootTestRun --console=plain`,
      cwd: "../backend",
      url: "http://localhost:8080/api/products",
      timeout: 240_000,
      reuseExistingServer,
    },
    {
      command: "npm run build && npm start",
      url: "http://localhost:3000/login",
      timeout: 120_000,
      reuseExistingServer,
    },
  ],
});
