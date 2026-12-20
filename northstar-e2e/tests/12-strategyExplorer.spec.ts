import { expect, test, type NorthstarApp } from "../support/northstar";

test.describe("策略探索测试", () => {
  test.describe.configure({ mode: "serial" });

  test.beforeAll(async ({ workerApp }) => {
    await workerApp.login();
    await workerApp.newMarketGateway(
      "PLAYBACK",
      ["螺纹钢指数"],
      {
        preStartDate: "2024-01-01",
        startDate: "2024-05-01",
        endDate: "2024-08-01",
        precision: "低",
        speed: "极速"
      },
      "螺纹钢指数"
    );
  });

  test.beforeEach(async ({ app }) => {
    await app.login();
  });

  function taskRow(app: NorthstarApp) {
    return app.page.locator(".el-table__row").filter({ hasText: "策略探索任务" });
  }

  test("能使用测试策略创建一个策略探索任务", async ({ page, app }) => {
    await app.goto("/module/strategy-explorer");
    await page.locator("#btnNewTask").click();
    await page.locator("#txtTaskName").fill("策略探索任务");
    for (const [id, value] of [
      ["txtProloadDate", "2024-01-01"],
      ["txtStartDate", "2024-05-01"],
      ["txtEndDate", "2024-08-01"]
    ]) {
      await page.locator(`#${id}`).fill(value);
      await page.locator(`#${id}`).press("Enter");
    }
    await page.locator("#txtInitBalance").fill("200000");
    await page.locator("#tabStrategy").click();
    await app.selectOption("optStrategy", "测试策略");
    await page.locator("#tabContracts").click();
    await app.searchAndSelect("optContracts", "螺纹钢指数");
    await page.locator("#btnSave").click();
    await expect(taskRow(app)).toBeVisible();
  });

  test("策略探索任务能运行回测", async ({ app }) => {
    await app.goto("/module/strategy-explorer");
    await taskRow(app).getByText("回测", { exact: true }).click();
    await expect(taskRow(app).locator(".el-progress")).toBeVisible();
  });

  test("能查看策略探索任务的测试报告并返回", async ({ page, app }) => {
    await app.goto("/module/strategy-explorer");
    await taskRow(app).getByText("回测报告", { exact: true }).click();
    await expect(page.locator("#btnBack")).toBeVisible();
    await expect(page.locator("#btnRefresh")).toBeVisible();
    await page.locator("#btnBack").click();
    await expect(page.locator("#btnNewTask")).toBeVisible();
  });

  test("能删除策略探索任务", async ({ page, app }) => {
    await app.goto("/module/strategy-explorer");
    await taskRow(app).getByText("移除", { exact: true }).click();
    await page.locator(".el-popconfirm .el-button--primary").click({ force: true });
    await expect(taskRow(app)).toHaveCount(0);
  });

  test.afterAll(async ({ workerApp }) => {
    await workerApp.reset();
  });
});
