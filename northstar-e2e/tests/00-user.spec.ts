import { expect, test } from "../support/northstar";

test.describe("用户登陆测试", () => {
  test.beforeEach(async ({ app }) => {
    await app.goto("/login");
  });

  test("用户输入正确的用户名密码，可登录跳转到工作台首页", async ({ page }) => {
    await page.locator("#username").fill(process.env.E2E_USERNAME ?? "e2e");
    await page.locator("#password").fill(process.env.E2E_PASSWORD ?? "654321");
    await page.locator("#btnLogin").click();
    await expect(page.locator("h1")).toContainText("欢迎使用Northstar盈富量化平台");
  });

  for (const [title, username, password] of [
    ["用户输入错误的用户名，提示“用户名或密码不正确”", "admin", "654321"],
    ["用户输入错误的密码，提示“用户名或密码不正确”", "e2e", "123456"]
  ]) {
    test(title, async ({ page, app }) => {
      await page.locator("#username").fill(username);
      await page.locator("#password").fill(password);
      await page.locator("#btnLogin").click();
      await app.catchErrorMessage("用户名或密码不正确");
    });
  }

  test("用户可通过工作台右上角退出登录，并跳转到登录页", async ({ page, app }) => {
    await app.login();
    await app.logout();
    await expect(page).toHaveURL(/\/login/);
  });
});
