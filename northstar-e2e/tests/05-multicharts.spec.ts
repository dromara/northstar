import { expect, test } from "../support/northstar";

test.describe.configure({ mode: "serial" });

test.describe("多图同列测试", () => {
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

  test("能创建1个图表", async ({ page, app }) => {
    await app.makeChart(1, "PLAYBACK", ["螺纹钢指数"], ["15m"]);
    await expect(page.locator("#chart1")).toBeVisible();
  });

  test("能创建2个图表", async ({ page, app }) => {
    await app.makeChart(2, "PLAYBACK", ["螺纹钢指数"], ["15m", "1h"]);
    await expect(page.locator("#chart1")).toBeVisible();
    await expect(page.locator("#chart2")).toBeVisible();
  });

  for (const [periods, count] of [[["15m"], 1], [["15m", "1h"], 2]] as const) {
    test(`图表数大于唯一组合时提示警告并中止操作（${periods.length === 1 ? "单品种单周期" : "单品种多周期"}）`, async ({ page, app }) => {
      await app.makeChart(6, "PLAYBACK", ["螺纹钢指数"], [...periods]);
      await expect(page.locator(".el-message--warning")).toContainText(`已自动调整为 ${count}`);
      await expect(page.locator("#chart1")).toHaveCount(0);
    });
  }

  test.afterAll(async ({ workerApp }) => {
    await workerApp.reset();
  });
});
