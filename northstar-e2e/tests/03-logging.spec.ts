import { expect, test } from "../support/northstar";

test.describe("日志测试", () => {
  test.beforeEach(async ({ app }) => {
    await app.login();
  });

  test("能正常显示平台日志", async ({ page, app }) => {
    await app.goto("/logging");
    await expect(page.locator("#txtLogContent")).not.toBeEmpty();
  });

  test("能设置日志级别", async ({ page, app }) => {
    await app.goto("/logging");
    for (const index of [1, 0, 2, 3, 4, 2]) {
      await page.locator(`#optLogLevel > :nth-child(${index + 1})`).click();
    }
    const content = page.locator("#txtLogContent");
    for (const level of ["DEBUG", "TRACE", "INFO", "WARN", "ERROR"]) {
      await expect(content).toContainText(`平台日志打印级别设置为：${level}`);
    }
  });

  test.afterAll(async ({ workerApp }) => {
    await workerApp.reset();
  });
});
